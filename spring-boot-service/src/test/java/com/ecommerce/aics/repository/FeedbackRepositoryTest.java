package com.ecommerce.aics.repository;

import com.ecommerce.aics.entity.FeedbackRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;
import software.amazon.awssdk.enhanced.dynamodb.Key;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * FeedbackRepository 单元测试
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("反馈存储库测试")
class FeedbackRepositoryTest {

    @Mock
    private DynamoDbTable<FeedbackRecord> feedbackTable;

    private FeedbackRepository feedbackRepository;

    @BeforeEach
    void setUp() {
        feedbackRepository = new FeedbackRepository(feedbackTable);
    }

    @Nested
    @DisplayName("保存反馈测试")
    class SaveTests {

        @Test
        @DisplayName("保存正面反馈")
        void shouldSavePositiveFeedback() {
            // Given
            FeedbackRecord feedback = FeedbackRecord.builder()
                    .sessionId("session-001")
                    .messageId("msg-001")
                    .userId("user-001")
                    .rating(5)
                    .feedbackType("positive")
                    .comment("非常满意")
                    .build();

            // When
            feedbackRepository.save(feedback);

            // Then
            ArgumentCaptor<FeedbackRecord> captor = ArgumentCaptor.forClass(FeedbackRecord.class);
            verify(feedbackTable).putItem(captor.capture());
            assertThat(captor.getValue().getRating()).isEqualTo(5);
        }

        @Test
        @DisplayName("保存负面反馈")
        void shouldSaveNegativeFeedback() {
            // Given
            FeedbackRecord feedback = FeedbackRecord.builder()
                    .sessionId("session-002")
                    .messageId("msg-002")
                    .rating(1)
                    .feedbackType("negative")
                    .comment("回答不准确")
                    .build();

            // When
            feedbackRepository.save(feedback);

            // Then
            verify(feedbackTable).putItem(feedback);
        }

        @Test
        @DisplayName("保存时自动生成ID")
        void shouldGenerateIdOnSave() {
            // Given
            FeedbackRecord feedback = FeedbackRecord.builder()
                    .sessionId("session-auto-id")
                    .messageId("msg-auto-id")
                    .rating(4)
                    .build();

            ArgumentCaptor<FeedbackRecord> captor = ArgumentCaptor.forClass(FeedbackRecord.class);

            // When
            feedbackRepository.save(feedback);

            // Then
            verify(feedbackTable).putItem(captor.capture());
            assertThat(captor.getValue().getFeedbackId()).isNotBlank();
        }
    }

    @Nested
    @DisplayName("查询反馈测试")
    class FindTests {

        @Test
        @DisplayName("根据会话ID查询反馈列表")
        void shouldFindBySessionId() {
            // Given
            String sessionId = "session-with-feedbacks";

            // When
            List<FeedbackRecord> feedbacks = feedbackRepository.findBySessionId(sessionId);

            // Then
            assertThat(feedbacks).isNotNull();
        }

        @Test
        @DisplayName("根据ID查询单个反馈")
        void shouldFindById() {
            // Given
            String feedbackId = "fb-001";
            FeedbackRecord expected = FeedbackRecord.builder()
                    .feedbackId(feedbackId)
                    .rating(5)
                    .build();
            when(feedbackTable.getItem(any(Key.class))).thenReturn(expected);

            // When
            Optional<FeedbackRecord> result = feedbackRepository.findById(feedbackId);

            // Then
            assertThat(result).isPresent();
            assertThat(result.get().getRating()).isEqualTo(5);
        }

        @Test
        @DisplayName("查询不存在的反馈返回空")
        void shouldReturnEmptyForNonExisting() {
            // Given
            when(feedbackTable.getItem(any(Key.class))).thenReturn(null);

            // When
            Optional<FeedbackRecord> result = feedbackRepository.findById("non-exist");

            // Then
            assertThat(result).isEmpty();
        }
    }

    @Nested
    @DisplayName("统计查询测试")
    class StatsTests {

        @Test
        @DisplayName("统计正面反馈数量")
        void shouldCountPositiveFeedbacks() {
            // When
            long count = feedbackRepository.countByFeedbackType("positive");

            // Then
            assertThat(count).isGreaterThanOrEqualTo(0);
        }

        @Test
        @DisplayName("计算平均评分")
        void shouldCalculateAverageRating() {
            // Given
            String sessionId = "session-avg";

            // When
            double avgRating = feedbackRepository.getAverageRating(sessionId);

            // Then
            assertThat(avgRating).isBetween(0.0, 5.0);
        }
    }

    @Nested
    @DisplayName("删除操作测试")
    class DeleteTests {

        @Test
        @DisplayName("根据ID删除反馈")
        void shouldDeleteById() {
            // Given
            String feedbackId = "fb-delete";
            FeedbackRecord existing = FeedbackRecord.builder()
                    .feedbackId(feedbackId)
                    .build();
            when(feedbackTable.getItem(any(Key.class))).thenReturn(existing);

            // When
            feedbackRepository.deleteById(feedbackId);

            // Then
            verify(feedbackTable).deleteItem(any(Key.class));
        }
    }
}
