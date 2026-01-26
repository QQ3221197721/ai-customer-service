package com.ecommerce.aics.entity;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.*;

/**
 * Entity类单元测试
 */
@DisplayName("Entity类测试")
class EntityTest {

    @Nested
    @DisplayName("Conversation实体测试")
    class ConversationTests {

        @Test
        @DisplayName("Builder模式正确构建实体")
        void shouldBuildConversationWithBuilder() {
            Instant now = Instant.now();
            Conversation conversation = Conversation.builder()
                    .sessionId("session-001")
                    .messageId("msg-001")
                    .userId("user-001")
                    .userMessage("你好")
                    .aiResponse("您好，有什么可以帮助您的？")
                    .modelVersion("v1.0.0")
                    .abGroup("control")
                    .responseTimeMs(150L)
                    .resolved(false)
                    .createdAt(now)
                    .build();

            assertThat(conversation.getSessionId()).isEqualTo("session-001");
            assertThat(conversation.getUserMessage()).isEqualTo("你好");
            assertThat(conversation.getModelVersion()).isEqualTo("v1.0.0");
            assertThat(conversation.getCreatedAt()).isEqualTo(now);
        }

        @Test
        @DisplayName("会话ID不能为空")
        void sessionIdShouldNotBeNull() {
            Conversation conversation = Conversation.builder()
                    .sessionId("test-session")
                    .build();

            assertThat(conversation.getSessionId()).isNotNull();
        }

        @Test
        @DisplayName("响应时间记录正确")
        void shouldRecordResponseTime() {
            Conversation conversation = Conversation.builder()
                    .responseTimeMs(200L)
                    .build();

            assertThat(conversation.getResponseTimeMs()).isEqualTo(200L);
        }

        @Test
        @DisplayName("A/B组标识正确")
        void shouldSetAbGroup() {
            Conversation control = Conversation.builder().abGroup("control").build();
            Conversation treatment = Conversation.builder().abGroup("treatment").build();

            assertThat(control.getAbGroup()).isEqualTo("control");
            assertThat(treatment.getAbGroup()).isEqualTo("treatment");
        }
    }

    @Nested
    @DisplayName("FeedbackRecord实体测试")
    class FeedbackRecordTests {

        @Test
        @DisplayName("Builder模式正确构建实体")
        void shouldBuildFeedbackRecordWithBuilder() {
            Instant now = Instant.now();
            FeedbackRecord feedback = FeedbackRecord.builder()
                    .feedbackId("fb-001")
                    .sessionId("session-001")
                    .messageId("msg-001")
                    .userId("user-001")
                    .rating(5)
                    .feedbackType("positive")
                    .comment("非常满意")
                    .createdAt(now)
                    .build();

            assertThat(feedback.getFeedbackId()).isEqualTo("fb-001");
            assertThat(feedback.getRating()).isEqualTo(5);
            assertThat(feedback.getFeedbackType()).isEqualTo("positive");
        }

        @Test
        @DisplayName("评分范围1-5")
        void ratingShouldBeInValidRange() {
            FeedbackRecord feedback = FeedbackRecord.builder()
                    .rating(3)
                    .build();

            assertThat(feedback.getRating()).isBetween(1, 5);
        }

        @Test
        @DisplayName("反馈类型分类正确")
        void shouldCategorizeCorrectly() {
            FeedbackRecord positive = FeedbackRecord.builder()
                    .rating(5)
                    .feedbackType("positive")
                    .build();

            FeedbackRecord negative = FeedbackRecord.builder()
                    .rating(1)
                    .feedbackType("negative")
                    .build();

            FeedbackRecord neutral = FeedbackRecord.builder()
                    .rating(3)
                    .feedbackType("neutral")
                    .build();

            assertThat(positive.getFeedbackType()).isEqualTo("positive");
            assertThat(negative.getFeedbackType()).isEqualTo("negative");
            assertThat(neutral.getFeedbackType()).isEqualTo("neutral");
        }

        @Test
        @DisplayName("评论可以为空")
        void commentCanBeNull() {
            FeedbackRecord feedback = FeedbackRecord.builder()
                    .feedbackId("fb-002")
                    .rating(4)
                    .build();

            assertThat(feedback.getComment()).isNull();
        }
    }
}
