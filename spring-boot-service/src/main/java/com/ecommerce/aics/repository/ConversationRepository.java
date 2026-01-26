package com.ecommerce.aics.repository;

import com.ecommerce.aics.entity.Conversation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Repository;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedClient;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryConditional;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;

import jakarta.annotation.PostConstruct;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * 会话记录数据访问层
 * 使用DynamoDB存储对话历史
 */
@Slf4j
@Repository
@RequiredArgsConstructor
public class ConversationRepository {

    private static final String TABLE_NAME = "ai-cs-conversations";
    private static final long TTL_DAYS = 90; // 90天后自动过期

    private final DynamoDbClient dynamoDbClient;
    private DynamoDbEnhancedClient enhancedClient;
    private DynamoDbTable<Conversation> conversationTable;

    @PostConstruct
    public void init() {
        this.enhancedClient = DynamoDbEnhancedClient.builder()
                .dynamoDbClient(dynamoDbClient)
                .build();
        this.conversationTable = enhancedClient.table(TABLE_NAME, 
                TableSchema.fromBean(Conversation.class));
    }

    /**
     * 保存会话记录
     */
    public Conversation save(Conversation conversation) {
        // 设置创建时间
        if (conversation.getCreatedAt() == null) {
            conversation.setCreatedAt(Instant.now());
        }
        // 设置TTL
        conversation.setTtl(Instant.now().plus(TTL_DAYS, ChronoUnit.DAYS).getEpochSecond());
        // 构建排序键
        if (conversation.getSessionMessageId() == null) {
            conversation.setSessionMessageId(
                    Conversation.buildSortKey(conversation.getSessionId(), conversation.getMessageIndex()));
        }
        
        conversationTable.putItem(conversation);
        log.debug("保存会话记录: userId={}, sessionId={}, messageIndex={}", 
                conversation.getUserId(), conversation.getSessionId(), conversation.getMessageIndex());
        
        return conversation;
    }

    /**
     * 根据用户ID和会话消息ID查询
     */
    public Optional<Conversation> findByUserIdAndSessionMessageId(String userId, String sessionMessageId) {
        Key key = Key.builder()
                .partitionValue(userId)
                .sortValue(sessionMessageId)
                .build();
        return Optional.ofNullable(conversationTable.getItem(key));
    }

    /**
     * 查询用户的所有会话记录
     */
    public List<Conversation> findByUserId(String userId) {
        QueryConditional queryConditional = QueryConditional.keyEqualTo(
                Key.builder().partitionValue(userId).build());
        
        return conversationTable.query(queryConditional)
                .items()
                .stream()
                .collect(Collectors.toList());
    }

    /**
     * 查询指定会话的所有消息
     */
    public List<Conversation> findBySessionId(String userId, String sessionId) {
        String sortKeyPrefix = sessionId + "#";
        QueryConditional queryConditional = QueryConditional.sortBeginsWith(
                Key.builder()
                        .partitionValue(userId)
                        .sortValue(sortKeyPrefix)
                        .build());
        
        return conversationTable.query(queryConditional)
                .items()
                .stream()
                .collect(Collectors.toList());
    }

    /**
     * 查询用户最近N条会话记录
     */
    public List<Conversation> findRecentByUserId(String userId, int limit) {
        QueryConditional queryConditional = QueryConditional.keyEqualTo(
                Key.builder().partitionValue(userId).build());
        
        return conversationTable.query(r -> r.queryConditional(queryConditional)
                        .scanIndexForward(false) // 倒序
                        .limit(limit))
                .items()
                .stream()
                .collect(Collectors.toList());
    }

    /**
     * 删除会话记录
     */
    public void delete(String userId, String sessionMessageId) {
        Key key = Key.builder()
                .partitionValue(userId)
                .sortValue(sessionMessageId)
                .build();
        conversationTable.deleteItem(key);
        log.debug("删除会话记录: userId={}, sessionMessageId={}", userId, sessionMessageId);
    }

    /**
     * 批量保存会话记录
     */
    public void saveAll(List<Conversation> conversations) {
        conversations.forEach(this::save);
    }
}
