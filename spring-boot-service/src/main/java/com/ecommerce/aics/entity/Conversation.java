package com.ecommerce.aics.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbPartitionKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSortKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSecondaryPartitionKey;

import java.time.Instant;
import java.util.List;

/**
 * 会话记录实体
 * 存储用户与AI客服的对话历史
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@DynamoDbBean
public class Conversation {

    /**
     * 用户ID（分区键）
     */
    private String userId;

    /**
     * 会话ID + 消息序号（排序键）
     */
    private String sessionMessageId;

    /**
     * 会话ID
     */
    private String sessionId;

    /**
     * 消息序号
     */
    private int messageIndex;

    /**
     * 用户消息
     */
    private String userMessage;

    /**
     * AI回复
     */
    private String aiReply;

    /**
     * 意图分类
     */
    private String intentCategory;

    /**
     * 意图子分类
     */
    private String intentSubCategory;

    /**
     * 置信度
     */
    private double confidence;

    /**
     * 使用的模型版本
     */
    private String modelVersion;

    /**
     * A/B测试分组
     */
    private String abTestGroup;

    /**
     * 是否转人工
     */
    private boolean escalated;

    /**
     * 转人工原因
     */
    private String escalationReason;

    /**
     * 响应时间(ms)
     */
    private long responseTimeMs;

    /**
     * 消息渠道
     */
    private String channel;

    /**
     * 关联订单ID
     */
    private String orderId;

    /**
     * 创建时间
     */
    private Instant createdAt;

    /**
     * TTL（用于自动过期清理）
     */
    private Long ttl;

    @DynamoDbPartitionKey
    public String getUserId() {
        return userId;
    }

    @DynamoDbSortKey
    public String getSessionMessageId() {
        return sessionMessageId;
    }

    @DynamoDbSecondaryPartitionKey(indexNames = {"sessionId-index"})
    public String getSessionId() {
        return sessionId;
    }

    /**
     * 构建排序键
     */
    public static String buildSortKey(String sessionId, int messageIndex) {
        return String.format("%s#%06d", sessionId, messageIndex);
    }
}
