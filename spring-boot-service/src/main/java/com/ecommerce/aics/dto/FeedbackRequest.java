package com.ecommerce.aics.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 用户反馈请求DTO
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FeedbackRequest {

    /**
     * 会话ID
     */
    @NotBlank(message = "会话ID不能为空")
    private String sessionId;

    /**
     * 用户ID
     */
    @NotBlank(message = "用户ID不能为空")
    private String userId;

    /**
     * 消息序号
     */
    private int messageIndex;

    /**
     * 反馈类型：helpful, not_helpful, wrong_answer, offensive
     */
    @NotBlank(message = "反馈类型不能为空")
    private String feedbackType;

    /**
     * 评分（1-5）
     */
    @Min(value = 1, message = "评分最低为1")
    @Max(value = 5, message = "评分最高为5")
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
     * 期望的正确回复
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
}
