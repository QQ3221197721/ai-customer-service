package com.ecommerce.aics.dto;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.*;

/**
 * DTO类单元测试
 */
@DisplayName("DTO类测试")
class DtoTest {

    @Nested
    @DisplayName("CustomerMessageRequest测试")
    class CustomerMessageRequestTests {

        @Test
        @DisplayName("Builder模式正确构建请求")
        void shouldBuildRequestWithBuilder() {
            CustomerMessageRequest request = CustomerMessageRequest.builder()
                    .sessionId("session-001")
                    .userId("user-001")
                    .message("你好，我想查询订单")
                    .context("订单相关")
                    .build();

            assertThat(request.getSessionId()).isEqualTo("session-001");
            assertThat(request.getUserId()).isEqualTo("user-001");
            assertThat(request.getMessage()).isEqualTo("你好，我想查询订单");
        }

        @Test
        @DisplayName("请求包含所有必要字段")
        void shouldContainAllRequiredFields() {
            CustomerMessageRequest request = CustomerMessageRequest.builder()
                    .sessionId("s1")
                    .userId("u1")
                    .message("test")
                    .build();

            assertThat(request.getSessionId()).isNotNull();
            assertThat(request.getUserId()).isNotNull();
            assertThat(request.getMessage()).isNotNull();
        }
    }

    @Nested
    @DisplayName("CustomerMessageResponse测试")
    class CustomerMessageResponseTests {

        @Test
        @DisplayName("Builder模式正确构建响应")
        void shouldBuildResponseWithBuilder() {
            CustomerMessageResponse response = CustomerMessageResponse.builder()
                    .sessionId("session-001")
                    .messageId("msg-001")
                    .reply("您好，请提供订单号")
                    .modelVersion("v1.0.0")
                    .responseTimeMs(150L)
                    .abGroup("control")
                    .build();

            assertThat(response.getSessionId()).isEqualTo("session-001");
            assertThat(response.getReply()).isEqualTo("您好，请提供订单号");
            assertThat(response.getModelVersion()).isEqualTo("v1.0.0");
            assertThat(response.getAbGroup()).isEqualTo("control");
        }

        @Test
        @DisplayName("响应时间为正数")
        void shouldHavePositiveResponseTime() {
            CustomerMessageResponse response = CustomerMessageResponse.builder()
                    .responseTimeMs(100L)
                    .build();

            assertThat(response.getResponseTimeMs()).isPositive();
        }
    }

    @Nested
    @DisplayName("FeedbackRequest测试")
    class FeedbackRequestTests {

        @Test
        @DisplayName("正面反馈请求构建正确")
        void shouldBuildPositiveFeedbackRequest() {
            FeedbackRequest request = FeedbackRequest.builder()
                    .sessionId("session-001")
                    .messageId("msg-001")
                    .userId("user-001")
                    .rating(5)
                    .feedbackType("positive")
                    .comment("回答很满意")
                    .build();

            assertThat(request.getRating()).isEqualTo(5);
            assertThat(request.getFeedbackType()).isEqualTo("positive");
        }

        @Test
        @DisplayName("评分在有效范围内")
        void shouldHaveValidRatingRange() {
            FeedbackRequest request = FeedbackRequest.builder()
                    .rating(3)
                    .build();

            assertThat(request.getRating()).isBetween(1, 5);
        }
    }

    @Nested
    @DisplayName("FeedbackResponse测试")
    class FeedbackResponseTests {

        @Test
        @DisplayName("成功响应构建正确")
        void shouldBuildSuccessResponse() {
            FeedbackResponse response = FeedbackResponse.builder()
                    .success(true)
                    .feedbackId("fb-001")
                    .message("反馈已记录")
                    .build();

            assertThat(response.isSuccess()).isTrue();
            assertThat(response.getFeedbackId()).isEqualTo("fb-001");
        }

        @Test
        @DisplayName("失败响应构建正确")
        void shouldBuildFailureResponse() {
            FeedbackResponse response = FeedbackResponse.builder()
                    .success(false)
                    .message("提交失败")
                    .build();

            assertThat(response.isSuccess()).isFalse();
        }
    }
}
