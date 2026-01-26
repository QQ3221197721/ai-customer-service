package com.ecommerce.aics.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbPartitionKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSortKey;

import java.time.Instant;

/**
 * 用户反馈记录实体
 * 用于收集用户对AI回复的反馈，支持模型持续优化
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@DynamoDbBean
public class FeedbackRecord {

    /**
     * 会话ID（分区键）
     */
    private String sessionId;

    /**
     * 反馈ID（排序键）
     */
    private String feedbackId;

    /**
     * 用户ID
     */
    private String userId;

    /**
     * 消息序号
     */
    private int messageIndex;

    /**
     * 反馈类型：helpful, not_helpful, wrong_answer, offensive
     */
    private String feedbackType;

    /**
     * 反馈评分（1-5）
     */
    private int rating;

    /**
     * 用户评论
     */
    private String comment;

    /**
     * 原始用户问题
     */
    private String originalQuestion;

    /**
     * AI回复内容
     */
    private String aiResponse;

    /**
     * 期望的正确回复（用户提供）
     */
    private String expectedResponse;

    /**
     * 使用的模型版本
     */
    private String modelVersion;

    /**
     * A/B测试分组
     */
    private String abTestGroup;

    /**
     * 意图分类
     */
    private String intentCategory;

    /**
     * 是否已用于模型训练
     */
    private boolean usedForTraining;

    /**
     * 标注状态：pending, reviewed, approved, rejected
     */
    private String labelStatus;

    /**
     * 标注人员
     */
    private String labeledBy;

    /**
     * 创建时间
     */
    private Instant createdAt;

    /**
     * 更新时间
     */
    private Instant updatedAt;

    @DynamoDbPartitionKey
    public String getSessionId() {
        return sessionId;
    }

    @DynamoDbSortKey
    public String getFeedbackId() {
        return feedbackId;
    }

    /**
     * 判断是否为正面反馈
     */
    public boolean isPositiveFeedback() {
        return "helpful".equals(feedbackType) || rating >= 4;
    }

    /**
     * 判断是否为负面反馈
     */
    public boolean isNegativeFeedback() {
        return "not_helpful".equals(feedbackType) || 
               "wrong_answer".equals(feedbackType) || 
               rating <= 2;
    }
}
