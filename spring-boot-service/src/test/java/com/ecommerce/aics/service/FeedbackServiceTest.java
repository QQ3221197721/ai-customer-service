package com.ecommerce.aics.service;

import com.ecommerce.aics.dto.FeedbackRequest;
import com.ecommerce.aics.dto.FeedbackResponse;
import com.ecommerce.aics.entity.FeedbackRecord;
import com.ecommerce.aics.repository.FeedbackRepository;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * FeedbackService 单元测试
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("用户反馈服务测试")
class FeedbackServiceTest {

    @Mock
    private FeedbackRepository feedbackRepository;

    private MeterRegistry meterRegistry;
    private FeedbackService feedbackService;

    @BeforeEach
    void setUp() {
        meterRegistry = new SimpleMeterRegistry();
        feedbackService = new FeedbackService(feedbackRepository, meterRegistry);
    }

    @Nested
    @DisplayName("提交反馈测试")
    class SubmitFeedbackTests {

        @Test
        @DisplayName("正面反馈提交成功")
        void shouldSubmitPositiveFeedback() {
            // Given
            FeedbackRequest request = FeedbackRequest.builder()
                    .sessionId("session-001")
                    .messageId("msg-001")
                    .userId("user-001")
                    .rating(5)
                    .feedbackType("positive")
                    .comment("很满意")
                    .build();

            // When
            FeedbackResponse response = feedbackService.submitFeedback(request);

            // Then
            assertThat(response).isNotNull();
            assertThat(response.isSuccess()).isTrue();
            assertThat(response.getFeedbackId()).isNotBlank();

            // 验证保存调用
            ArgumentCaptor<FeedbackRecord> captor = ArgumentCaptor.forClass(FeedbackRecord.class);
            verify(feedbackRepository).save(captor.capture());

            FeedbackRecord saved = captor.getValue();
            assertThat(saved.getSessionId()).isEqualTo("session-001");
            assertThat(saved.getRating()).isEqualTo(5);
            assertThat(saved.getFeedbackType()).isEqualTo("positive");
        }

        @Test
        @DisplayName("负面反馈提交成功")
        void shouldSubmitNegativeFeedback() {
            // Given
            FeedbackRequest request = FeedbackRequest.builder()
                    .sessionId("session-002")
                    .messageId("msg-002")
                    .userId("user-002")
                    .rating(1)
                    .feedbackType("negative")
                    .comment("回答不准确")
                    .build();

            // When
            FeedbackResponse response = feedbackService.submitFeedback(request);

            // Then
            assertThat(response.isSuccess()).isTrue();
            verify(feedbackRepository).save(any(FeedbackRecord.class));
        }

        @Test
        @DisplayName("中性反馈提交成功")
        void shouldSubmitNeutralFeedback() {
            // Given
            FeedbackRequest request = FeedbackRequest.builder()
                    .sessionId("session-003")
                    .messageId("msg-003")
                    .userId("user-003")
                    .rating(3)
                    .feedbackType("neutral")
                    .build();

            // When
            FeedbackResponse response = feedbackService.submitFeedback(request);

            // Then
            assertThat(response.isSuccess()).isTrue();
        }

        @Test
        @DisplayName("保存失败时返回错误响应")
        void shouldReturnErrorWhenSaveFails() {
            // Given
            FeedbackRequest request = FeedbackRequest.builder()
                    .sessionId("session-error")
                    .messageId("msg-error")
                    .userId("user-error")
                    .rating(5)
                    .build();

            doThrow(new RuntimeException("DB Error")).when(feedbackRepository).save(any());

            // When & Then
            assertThatThrownBy(() -> feedbackService.submitFeedback(request))
                    .isInstanceOf(RuntimeException.class);
        }
    }

    @Nested
    @DisplayName("获取会话反馈测试")
    class GetSessionFeedbacksTests {

        @Test
        @DisplayName("获取存在的会话反馈")
        void shouldGetExistingSessionFeedbacks() {
            // Given
            String sessionId = "session-with-feedbacks";
            List<FeedbackRecord> mockFeedbacks = List.of(
                    createFeedbackRecord(sessionId, "msg-1", 5),
                    createFeedbackRecord(sessionId, "msg-2", 4)
            );
            when(feedbackRepository.findBySessionId(sessionId)).thenReturn(mockFeedbacks);

            // When
            List<FeedbackRecord> result = feedbackService.getSessionFeedbacks(sessionId);

            // Then
            assertThat(result).hasSize(2);
            assertThat(result.get(0).getRating()).isEqualTo(5);
        }

        @Test
        @DisplayName("获取不存在的会话反馈返回空列表")
        void shouldReturnEmptyListForNonExistingSession() {
            // Given
            String sessionId = "non-existing-session";
            when(feedbackRepository.findBySessionId(sessionId)).thenReturn(List.of());

            // When
            List<FeedbackRecord> result = feedbackService.getSessionFeedbacks(sessionId);

            // Then
            assertThat(result).isEmpty();
        }
    }

    @Nested
    @DisplayName("异步处理反馈测试")
    class ProcessFeedbackForTrainingTests {

        @Test
        @DisplayName("异步处理正面反馈")
        void shouldProcessPositiveFeedbackAsync() {
            // Given
            String sessionId = "session-train";
            String messageId = "msg-train";
            int rating = 5;

            // When
            CompletableFuture<Void> future = feedbackService.processFeedbackForTraining(
                    sessionId, messageId, rating);

            // Then
            assertThat(future).isNotNull();
            // 异步任务不应抛出异常
            assertThatCode(future::join).doesNotThrowAnyException();
        }

        @Test
        @DisplayName("异步处理负面反馈用于模型优化")
        void shouldProcessNegativeFeedbackForOptimization() {
            // Given
            String sessionId = "session-neg";
            String messageId = "msg-neg";
            int rating = 1;

            // When
            CompletableFuture<Void> future = feedbackService.processFeedbackForTraining(
                    sessionId, messageId, rating);

            // Then
            assertThat(future).isNotNull();
        }
    }

    @Nested
    @DisplayName("指标记录测试")
    class MetricsTests {

        @Test
        @DisplayName("正面反馈增加正面计数器")
        void shouldIncrementPositiveCounter() {
            // Given
            FeedbackRequest request = FeedbackRequest.builder()
                    .sessionId("session-metric")
                    .messageId("msg-metric")
                    .userId("user-metric")
                    .rating(5)
                    .feedbackType("positive")
                    .build();

            // When
            feedbackService.submitFeedback(request);

            // Then - 验证指标已记录
            assertThat(meterRegistry.find("ai_cs_feedback_total").counter()).isNotNull();
        }

        @Test
        @DisplayName("负面反馈增加负面计数器")
        void shouldIncrementNegativeCounter() {
            // Given
            FeedbackRequest request = FeedbackRequest.builder()
                    .sessionId("session-neg-metric")
                    .messageId("msg-neg-metric")
                    .userId("user-neg-metric")
                    .rating(1)
                    .feedbackType("negative")
                    .build();

            // When
            feedbackService.submitFeedback(request);

            // Then
            assertThat(meterRegistry.find("ai_cs_feedback_total").counter()).isNotNull();
        }
    }

    // 辅助方法
    private FeedbackRecord createFeedbackRecord(String sessionId, String messageId, int rating) {
        return FeedbackRecord.builder()
                .sessionId(sessionId)
                .messageId(messageId)
                .userId("test-user")
                .rating(rating)
                .feedbackType(rating >= 4 ? "positive" : (rating <= 2 ? "negative" : "neutral"))
                .build();
    }
}
