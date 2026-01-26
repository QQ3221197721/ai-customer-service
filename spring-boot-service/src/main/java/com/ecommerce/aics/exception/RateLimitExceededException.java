package com.ecommerce.aics.exception;

import lombok.Getter;

/**
 * 限流异常
 */
@Getter
public class RateLimitExceededException extends RuntimeException {

    private final String userId;
    private final int currentRate;
    private final int maxRate;

    public RateLimitExceededException(String userId, int currentRate, int maxRate) {
        super(String.format("用户 %s 请求频率 %d 超过限制 %d", userId, currentRate, maxRate));
        this.userId = userId;
        this.currentRate = currentRate;
        this.maxRate = maxRate;
    }
}
