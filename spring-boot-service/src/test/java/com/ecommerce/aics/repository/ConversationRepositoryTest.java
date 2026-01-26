package com.ecommerce.aics.repository;

import com.ecommerce.aics.entity.Conversation;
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
import software.amazon.awssdk.enhanced.dynamodb.model.QueryConditional;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryEnhancedRequest;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * ConversationRepository 单元测试
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("会话存储库测试")
class ConversationRepositoryTest {

    @Mock
    private DynamoDbTable<Conversation> conversationTable;

    private ConversationRepository conversationRepository;

    @BeforeEach
    void setUp() {
        conversationRepository = new ConversationRepository(conversationTable);
    }

    @Nested
    @DisplayName("保存会话测试")
    class SaveTests {

        @Test
        @DisplayName("成功保存新会话")
        void shouldSaveNewConversation() {
            // Given
            Conversation conversation = Conversation.builder()
                    .sessionId("session-001")
                    .userId("user-001")
                    .userMessage("你好")
                    .aiResponse("您好，有什么可以帮助您的？")
                    .modelVersion("v1.0.0")
                    .responseTimeMs(150L)
                    .build();

            // When
            conversationRepository.save(conversation);

            // Then
            verify(conversationTable).putItem(conversation);
        }

        @Test
        @DisplayName("保存时自动设置时间戳")
        void shouldSetTimestampOnSave() {
            // Given
            Conversation conversation = Conversation.builder()
                    .sessionId("session-002")
                    .userId("user-002")
                    .userMessage("订单查询")
                    .aiResponse("请提供订单号")
                    .build();

            ArgumentCaptor<Conversation> captor = ArgumentCaptor.forClass(Conversation.class);

            // When
            conversationRepository.save(conversation);

            // Then
            verify(conversationTable).putItem(captor.capture());
            assertThat(captor.getValue().getCreatedAt()).isNotNull();
        }
    }

    @Nested
    @DisplayName("查询会话测试")
    class FindTests {

        @Test
        @DisplayName("根据ID查询存在的会话")
        void shouldFindExistingConversation() {
            // Given
            String sessionId = "session-find";
            String messageId = "msg-find";
            Conversation expected = Conversation.builder()
                    .sessionId(sessionId)
                    .messageId(messageId)
                    .userId("user-001")
                    .build();

            when(conversationTable.getItem(any(Key.class))).thenReturn(expected);

            // When
            Optional<Conversation> result = conversationRepository.findById(sessionId, messageId);

            // Then
            assertThat(result).isPresent();
            assertThat(result.get().getSessionId()).isEqualTo(sessionId);
        }

        @Test
        @DisplayName("查询不存在的会话返回空")
        void shouldReturnEmptyForNonExisting() {
            // Given
            when(conversationTable.getItem(any(Key.class))).thenReturn(null);

            // When
            Optional<Conversation> result = conversationRepository.findById("non-exist", "non-exist");

            // Then
            assertThat(result).isEmpty();
        }
    }

    @Nested
    @DisplayName("批量操作测试")
    class BatchTests {

        @Test
        @DisplayName("批量保存会话")
        void shouldBatchSaveConversations() {
            // Given
            List<Conversation> conversations = List.of(
                    Conversation.builder().sessionId("batch-1").userId("user-1").build(),
                    Conversation.builder().sessionId("batch-2").userId("user-2").build()
            );

            // When
            conversationRepository.batchSave(conversations);

            // Then
            verify(conversationTable, times(2)).putItem(any(Conversation.class));
        }
    }

    @Nested
    @DisplayName("统计查询测试")
    class StatsTests {

        @Test
        @DisplayName("统计用户会话数")
        void shouldCountUserConversations() {
            // Given
            String userId = "user-stats";

            // When
            long count = conversationRepository.countByUserId(userId);

            // Then
            assertThat(count).isGreaterThanOrEqualTo(0);
        }
    }
}
