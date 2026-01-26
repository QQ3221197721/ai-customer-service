package com.ecommerce.aics.config;

import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.retry.RetryRegistry;
import io.github.resilience4j.timelimiter.TimeLimiterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.*;

/**
 * ResilienceConfig 单元测试
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("熔断配置测试")
class ResilienceConfigTest {

    private ResilienceConfig resilienceConfig;

    @BeforeEach
    void setUp() {
        resilienceConfig = new ResilienceConfig();
    }

    @Nested
    @DisplayName("熔断器配置测试")
    class CircuitBreakerTests {

        @Test
        @DisplayName("熔断器注册表创建成功")
        void shouldCreateCircuitBreakerRegistry() {
            CircuitBreakerRegistry registry = resilienceConfig.circuitBreakerRegistry();

            assertThat(registry).isNotNull();
            assertThat(registry.getAllCircuitBreakers()).isNotEmpty();
        }

        @Test
        @DisplayName("SageMaker熔断器配置正确")
        void shouldConfigureSageMakerCircuitBreaker() {
            CircuitBreakerRegistry registry = resilienceConfig.circuitBreakerRegistry();
            var cb = registry.circuitBreaker(ResilienceConfig.SAGEMAKER_CB);

            assertThat(cb).isNotNull();
            assertThat(cb.getCircuitBreakerConfig().getFailureRateThreshold()).isEqualTo(50f);
        }

        @Test
        @DisplayName("DynamoDB熔断器配置正确")
        void shouldConfigureDynamoDBCircuitBreaker() {
            CircuitBreakerRegistry registry = resilienceConfig.circuitBreakerRegistry();
            var cb = registry.circuitBreaker(ResilienceConfig.DYNAMODB_CB);

            assertThat(cb).isNotNull();
            assertThat(cb.getCircuitBreakerConfig().getFailureRateThreshold()).isEqualTo(60f);
        }
    }

    @Nested
    @DisplayName("重试配置测试")
    class RetryTests {

        @Test
        @DisplayName("重试注册表创建成功")
        void shouldCreateRetryRegistry() {
            RetryRegistry registry = resilienceConfig.retryRegistry();

            assertThat(registry).isNotNull();
        }

        @Test
        @DisplayName("SageMaker重试配置正确")
        void shouldConfigureSageMakerRetry() {
            RetryRegistry registry = resilienceConfig.retryRegistry();
            var retry = registry.retry(ResilienceConfig.SAGEMAKER_CB);

            assertThat(retry).isNotNull();
            assertThat(retry.getRetryConfig().getMaxAttempts()).isEqualTo(3);
        }
    }

    @Nested
    @DisplayName("超时配置测试")
    class TimeLimiterTests {

        @Test
        @DisplayName("超时注册表创建成功")
        void shouldCreateTimeLimiterRegistry() {
            TimeLimiterRegistry registry = resilienceConfig.timeLimiterRegistry();

            assertThat(registry).isNotNull();
        }

        @Test
        @DisplayName("SageMaker超时配置为3秒")
        void shouldConfigureSageMakerTimeout() {
            TimeLimiterRegistry registry = resilienceConfig.timeLimiterRegistry();
            var limiter = registry.timeLimiter(ResilienceConfig.SAGEMAKER_CB);

            assertThat(limiter).isNotNull();
            assertThat(limiter.getTimeLimiterConfig().getTimeoutDuration().getSeconds()).isEqualTo(3);
        }
    }
}
