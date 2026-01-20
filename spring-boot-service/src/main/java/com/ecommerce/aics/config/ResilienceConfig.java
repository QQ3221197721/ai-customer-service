package com.ecommerce.aics.config;

import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.retry.RetryConfig;
import io.github.resilience4j.retry.RetryRegistry;
import io.github.resilience4j.timelimiter.TimeLimiterConfig;
import io.github.resilience4j.timelimiter.TimeLimiterRegistry;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/**
 * 熔断与重试配置
 * 
 * 策略说明：
 * - SageMaker调用：3s超时，3次重试，50%失败率熔断
 * - DynamoDB调用：1s超时，2次重试，60%失败率熔断
 * - 外部API调用：5s超时，2次重试，40%失败率熔断
 */
@Configuration
public class ResilienceConfig {

    public static final String SAGEMAKER_CB = "sagemaker";
    public static final String DYNAMODB_CB = "dynamodb";
    public static final String EXTERNAL_API_CB = "externalApi";

    @Bean
    public CircuitBreakerRegistry circuitBreakerRegistry() {
        // SageMaker熔断配置
        CircuitBreakerConfig sagemakerConfig = CircuitBreakerConfig.custom()
                .failureRateThreshold(50)
                .slowCallRateThreshold(80)
                .slowCallDurationThreshold(Duration.ofSeconds(2))
                .waitDurationInOpenState(Duration.ofSeconds(30))
                .permittedNumberOfCallsInHalfOpenState(5)
                .slidingWindowSize(20)
                .slidingWindowType(CircuitBreakerConfig.SlidingWindowType.COUNT_BASED)
                .minimumNumberOfCalls(10)
                .build();

        // DynamoDB熔断配置
        CircuitBreakerConfig dynamoConfig = CircuitBreakerConfig.custom()
                .failureRateThreshold(60)
                .slowCallRateThreshold(90)
                .slowCallDurationThreshold(Duration.ofMillis(500))
                .waitDurationInOpenState(Duration.ofSeconds(20))
                .permittedNumberOfCallsInHalfOpenState(3)
                .slidingWindowSize(30)
                .minimumNumberOfCalls(5)
                .build();

        // 外部API熔断配置
        CircuitBreakerConfig externalConfig = CircuitBreakerConfig.custom()
                .failureRateThreshold(40)
                .slowCallRateThreshold(70)
                .slowCallDurationThreshold(Duration.ofSeconds(3))
                .waitDurationInOpenState(Duration.ofSeconds(60))
                .permittedNumberOfCallsInHalfOpenState(3)
                .slidingWindowSize(15)
                .minimumNumberOfCalls(5)
                .build();

        return CircuitBreakerRegistry.of(java.util.Map.of(
                SAGEMAKER_CB, sagemakerConfig,
                DYNAMODB_CB, dynamoConfig,
                EXTERNAL_API_CB, externalConfig
        ));
    }

    @Bean
    public RetryRegistry retryRegistry() {
        // SageMaker重试配置
        RetryConfig sagemakerRetry = RetryConfig.custom()
                .maxAttempts(3)
                .waitDuration(Duration.ofMillis(500))
                .retryExceptions(Exception.class)
                .ignoreExceptions(IllegalArgumentException.class)
                .build();

        // DynamoDB重试配置
        RetryConfig dynamoRetry = RetryConfig.custom()
                .maxAttempts(2)
                .waitDuration(Duration.ofMillis(200))
                .build();

        return RetryRegistry.of(java.util.Map.of(
                SAGEMAKER_CB, sagemakerRetry,
                DYNAMODB_CB, dynamoRetry
        ));
    }

    @Bean
    public TimeLimiterRegistry timeLimiterRegistry() {
        // SageMaker超时配置
        TimeLimiterConfig sagemakerTimeout = TimeLimiterConfig.custom()
                .timeoutDuration(Duration.ofSeconds(3))
                .cancelRunningFuture(true)
                .build();

        // DynamoDB超时配置
        TimeLimiterConfig dynamoTimeout = TimeLimiterConfig.custom()
                .timeoutDuration(Duration.ofSeconds(1))
                .cancelRunningFuture(true)
                .build();

        // 外部API超时配置
        TimeLimiterConfig externalTimeout = TimeLimiterConfig.custom()
                .timeoutDuration(Duration.ofSeconds(5))
                .cancelRunningFuture(true)
                .build();

        return TimeLimiterRegistry.of(java.util.Map.of(
                SAGEMAKER_CB, sagemakerTimeout,
                DYNAMODB_CB, dynamoTimeout,
                EXTERNAL_API_CB, externalTimeout
        ));
    }
}
