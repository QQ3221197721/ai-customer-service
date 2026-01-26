package com.ecommerce.aics.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 客服消息响应DTO
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CustomerMessageResponse {

    /**
     * 会话ID
     */
    private String sessionId;

    /**
     * AI回复内容
     */
    private String reply;

    /**
     * 意图分类结果
     */
    private IntentResult intent;

    /**
     * 是否需要转人工
     */
    private boolean needEscalation;

    /**
     * 转人工原因
     */
    private String escalationReason;

    /**
     * 置信度分数
     */
    private double confidence;

    /**
     * 推荐的快捷操作
     */
    private List<QuickAction> quickActions;

    /**
     * 响应时间(ms)
     */
    private long responseTimeMs;

    /**
     * 使用的模型版本
     */
    private String modelVersion;

    /**
     * A/B测试分组
     */
    private String abTestGroup;

    /**
     * 意图分类结果
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class IntentResult {
        private String category;      // 一级意图：订单、商品、物流、售后等
        private String subCategory;   // 二级意图：查询、退款、投诉等
        private double score;         // 置信度
    }

    /**
     * 快捷操作
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class QuickAction {
        private String actionType;    // 操作类型
        private String label;         // 显示标签
        private String actionUrl;     // 操作链接
    }
}
