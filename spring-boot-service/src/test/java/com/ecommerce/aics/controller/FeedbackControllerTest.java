package com.ecommerce.aics.controller;

import com.ecommerce.aics.dto.FeedbackRequest;
import com.ecommerce.aics.dto.FeedbackResponse;
import com.ecommerce.aics.entity.FeedbackRecord;
import com.ecommerce.aics.service.FeedbackService;
import com.ecommerce.aics.service.MetricsReportService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * FeedbackController 单元测试
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("反馈控制器测试")
class FeedbackControllerTest {

    @Mock
    private FeedbackService feedbackService;

    @Mock
    private MetricsReportService metricsReportService;

    @InjectMocks
    private FeedbackController feedbackController;

    private MockMvc mockMvc;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(feedbackController).build();
        objectMapper = new ObjectMapper();
    }

    @Nested
    @DisplayName("提交反馈接口测试")
    class SubmitFeedbackTests {

        @Test
        @DisplayName("成功提交正面反馈")
        void shouldSubmitPositiveFeedback() throws Exception {
            // Given
            FeedbackRequest request = FeedbackRequest.builder()
                    .sessionId("session-001")
                    .messageId("msg-001")
                    .userId("user-001")
                    .rating(5)
                    .feedbackType("positive")
                    .comment("Great answer!")
                    .build();

            FeedbackResponse response = FeedbackResponse.builder()
                    .success(true)
                    .feedbackId("fb-001")
                    .message("反馈已记录")
                    .build();

            when(feedbackService.submitFeedback(any(FeedbackRequest.class))).thenReturn(response);
            when(feedbackService.processFeedbackForTraining(anyString(), anyString(), anyInt()))
                    .thenReturn(CompletableFuture.completedFuture(null));

            // When & Then
            mockMvc.perform(post("/api/v1/feedback")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.feedbackId").value("fb-001"));

            verify(feedbackService).submitFeedback(any(FeedbackRequest.class));
            verify(feedbackService).processFeedbackForTraining("session-001", "msg-001", 5);
        }

        @Test
        @DisplayName("成功提交负面反馈")
        void shouldSubmitNegativeFeedback() throws Exception {
            // Given
            FeedbackRequest request = FeedbackRequest.builder()
                    .sessionId("session-002")
                    .messageId("msg-002")
                    .userId("user-002")
                    .rating(1)
                    .feedbackType("negative")
                    .comment("Not helpful")
                    .build();

            FeedbackResponse response = FeedbackResponse.builder()
                    .success(true)
                    .feedbackId("fb-002")
                    .build();

            when(feedbackService.submitFeedback(any())).thenReturn(response);
            when(feedbackService.processFeedbackForTraining(anyString(), anyString(), anyInt()))
                    .thenReturn(CompletableFuture.completedFuture(null));

            // When & Then
            mockMvc.perform(post("/api/v1/feedback")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true));
        }
    }

    @Nested
    @DisplayName("获取会话反馈测试")
    class GetSessionFeedbackTests {

        @Test
        @DisplayName("获取存在会话的反馈列表")
        void shouldGetFeedbacksForSession() throws Exception {
            // Given
            String sessionId = "session-with-feedback";
            List<FeedbackRecord> feedbacks = List.of(
                    FeedbackRecord.builder()
                            .sessionId(sessionId)
                            .messageId("msg-1")
                            .rating(5)
                            .build(),
                    FeedbackRecord.builder()
                            .sessionId(sessionId)
                            .messageId("msg-2")
                            .rating(4)
                            .build()
            );

            when(feedbackService.getSessionFeedbacks(sessionId)).thenReturn(feedbacks);

            // When & Then
            mockMvc.perform(get("/api/v1/feedback/session/{sessionId}", sessionId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.sessionId").value(sessionId))
                    .andExpect(jsonPath("$.feedbacks").isArray())
                    .andExpect(jsonPath("$.feedbacks.length()").value(2));
        }

        @Test
        @DisplayName("获取不存在会话的反馈返回空列表")
        void shouldReturnEmptyListForNonExistingSession() throws Exception {
            // Given
            String sessionId = "non-existing";
            when(feedbackService.getSessionFeedbacks(sessionId)).thenReturn(List.of());

            // When & Then
            mockMvc.perform(get("/api/v1/feedback/session/{sessionId}", sessionId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.feedbacks").isEmpty());
        }
    }

    @Nested
    @DisplayName("获取统计信息测试")
    class GetStatsTests {

        @Test
        @DisplayName("获取反馈统计信息")
        void shouldGetFeedbackStats() throws Exception {
            // Given
            Map<String, Object> stats = Map.of(
                    "totalRequests", 1000L,
                    "totalResolved", 850L,
                    "resolutionRate", "85.00%",
                    "currentQps", "10.5"
            );
            when(metricsReportService.getStatsSummary()).thenReturn(stats);

            // When & Then
            mockMvc.perform(get("/api/v1/feedback/stats"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalRequests").value(1000))
                    .andExpect(jsonPath("$.resolutionRate").value("85.00%"));
        }
    }

    @Nested
    @DisplayName("批量提交反馈测试")
    class BatchSubmitTests {

        @Test
        @DisplayName("批量提交全部成功")
        void shouldBatchSubmitAllSuccess() throws Exception {
            // Given
            List<FeedbackRequest> requests = List.of(
                    FeedbackRequest.builder()
                            .sessionId("batch-1")
                            .messageId("msg-1")
                            .rating(5)
                            .build(),
                    FeedbackRequest.builder()
                            .sessionId("batch-2")
                            .messageId("msg-2")
                            .rating(4)
                            .build()
            );

            when(feedbackService.submitFeedback(any())).thenReturn(
                    FeedbackResponse.builder().success(true).build()
            );

            // When & Then
            mockMvc.perform(post("/api/v1/feedback/batch")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(requests)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.total").value(2))
                    .andExpect(jsonPath("$.success").value(2))
                    .andExpect(jsonPath("$.failed").value(0));
        }

        @Test
        @DisplayName("批量提交部分失败")
        void shouldHandlePartialFailure() throws Exception {
            // Given
            List<FeedbackRequest> requests = List.of(
                    FeedbackRequest.builder()
                            .sessionId("batch-success")
                            .messageId("msg-1")
                            .rating(5)
                            .build(),
                    FeedbackRequest.builder()
                            .sessionId("batch-fail")
                            .messageId("msg-2")
                            .rating(3)
                            .build()
            );

            when(feedbackService.submitFeedback(any()))
                    .thenReturn(FeedbackResponse.builder().success(true).build())
                    .thenThrow(new RuntimeException("Save failed"));

            // When & Then
            mockMvc.perform(post("/api/v1/feedback/batch")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(requests)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.total").value(2))
                    .andExpect(jsonPath("$.success").value(1))
                    .andExpect(jsonPath("$.failed").value(1));
        }
    }
}
