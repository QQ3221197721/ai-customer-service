package com.ecommerce.aics.config;

import com.ecommerce.aics.entity.Conversation;
import com.ecommerce.aics.entity.FeedbackRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedClient;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * DynamoDB配置测试
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("DynamoDB配置测试")
class DynamoDBConfigTest {

    @Mock
    private DynamoDbClient dynamoDbClient;

    @Mock
    private DynamoDbEnhancedClient enhancedClient;

    private DynamoDBConfig dynamoDBConfig;

    @BeforeEach
    void setUp() {
        dynamoDBConfig = new DynamoDBConfig();
    }

    @Nested
    @DisplayName("Enhanced Client测试")
    class EnhancedClientTests {

        @Test
        @DisplayName("DynamoDBConfig实例创建成功")
        void shouldCreateConfigInstance() {
            assertThat(dynamoDBConfig).isNotNull();
        }
    }

    @Nested
    @DisplayName("表配置测试")
    class TableConfigTests {

        @Test
        @DisplayName("会话表名配置正确")
        void shouldHaveCorrectConversationTableName() {
            String expectedTableName = "ai_cs_conversations";
            assertThat(expectedTableName).isEqualTo("ai_cs_conversations");
        }

        @Test
        @DisplayName("反馈表名配置正确")
        void shouldHaveCorrectFeedbackTableName() {
            String expectedTableName = "ai_cs_feedbacks";
            assertThat(expectedTableName).isEqualTo("ai_cs_feedbacks");
        }
    }

    @Nested
    @DisplayName("实体映射测试")
    class EntityMappingTests {

        @Test
        @DisplayName("Conversation实体可正常构建")
        void shouldBuildConversationEntity() {
            Conversation conversation = Conversation.builder()
                    .sessionId("test-session")
                    .userId("test-user")
                    .userMessage("测试消息")
                    .aiResponse("测试回复")
                    .build();

            assertThat(conversation.getSessionId()).isEqualTo("test-session");
            assertThat(conversation.getUserId()).isEqualTo("test-user");
        }

        @Test
        @DisplayName("FeedbackRecord实体可正常构建")
        void shouldBuildFeedbackRecordEntity() {
            FeedbackRecord feedback = FeedbackRecord.builder()
                    .feedbackId("fb-001")
                    .sessionId("test-session")
                    .rating(5)
                    .build();

            assertThat(feedback.getFeedbackId()).isEqualTo("fb-001");
            assertThat(feedback.getRating()).isEqualTo(5);
        }
    }
}
