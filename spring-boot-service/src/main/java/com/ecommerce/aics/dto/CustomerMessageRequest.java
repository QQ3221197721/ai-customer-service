package com.ecommerce.aics.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 客服消息请求DTO
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CustomerMessageRequest {

    /**
     * 用户ID
     */
    @NotBlank(message = "用户ID不能为空")
    private String userId;

    /**
     * 会话ID
     */
    @NotBlank(message = "会话ID不能为空")
    private String sessionId;

    /**
     * 用户消息内容
     */
    @NotBlank(message = "消息内容不能为空")
    @Size(max = 2000, message = "消息内容不能超过2000字符")
    private String message;

    /**
     * 消息来源渠道
     */
    private String channel;

    /**
     * 订单ID（可选，用于订单相关查询）
     */
    private String orderId;

    /**
     * 商品ID（可选，用于商品相关查询）
     */
    private String productId;

    /**
     * 用户设备信息
     */
    private String deviceInfo;

    /**
     * 请求时间戳
     */
    private Long timestamp;
}
