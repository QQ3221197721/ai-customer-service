package com.ecommerce.aics.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * 用户反馈响应DTO
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FeedbackResponse {

    /**
     * 反馈ID
     */
    private String feedbackId;

    /**
     * 会话ID
     */
    private String sessionId;

    /**
     * 反馈类型
     */
    private String feedbackType;

    /**
     * 评分
     */
    private int rating;

    /**
     * 处理状态
     */
    private String status;

    /**
     * 响应消息
     */
    private String message;

    /**
     * 创建时间
     */
    private Instant createdAt;
}
