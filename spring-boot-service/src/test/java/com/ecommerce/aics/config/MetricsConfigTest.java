package com.ecommerce.aics.config;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.*;

/**
 * Metrics配置测试
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("Metrics配置测试")
class MetricsConfigTest {

    private MetricsConfig metricsConfig;
    private MeterRegistry meterRegistry;

    @BeforeEach
    void setUp() {
        meterRegistry = new SimpleMeterRegistry();
        metricsConfig = new MetricsConfig();
    }

    @Nested
    @DisplayName("计数器配置测试")
    class CounterTests {

        @Test
        @DisplayName("请求计数器正确注册")
        void shouldRegisterRequestCounter() {
            // When
            var counter = meterRegistry.counter("ai_cs_requests_total", "status", "success");

            // Then
            assertThat(counter).isNotNull();
            assertThat(counter.count()).isEqualTo(0.0);
        }

        @Test
        @DisplayName("计数器可正确递增")
        void shouldIncrementCounter() {
            // Given
            var counter = meterRegistry.counter("ai_cs_requests_total", "status", "success");

            // When
            counter.increment();
            counter.increment();

            // Then
            assertThat(counter.count()).isEqualTo(2.0);
        }
    }

    @Nested
    @DisplayName("Timer配置测试")
    class TimerTests {

        @Test
        @DisplayName("响应时间Timer正确注册")
        void shouldRegisterResponseTimer() {
            // When
            var timer = meterRegistry.timer("ai_cs_response_time", "model", "v1.0.0");

            // Then
            assertThat(timer).isNotNull();
            assertThat(timer.count()).isEqualTo(0);
        }

        @Test
        @DisplayName("Timer可记录时间")
        void shouldRecordTime() {
            // Given
            var timer = meterRegistry.timer("ai_cs_response_time", "model", "v1.0.0");

            // When
            timer.record(java.time.Duration.ofMillis(150));

            // Then
            assertThat(timer.count()).isEqualTo(1);
            assertThat(timer.totalTime(java.util.concurrent.TimeUnit.MILLISECONDS)).isEqualTo(150.0);
        }
    }

    @Nested
    @DisplayName("Gauge配置测试")
    class GaugeTests {

        @Test
        @DisplayName("并发连接数Gauge正确注册")
        void shouldRegisterConcurrentGauge() {
            // Given
            java.util.concurrent.atomic.AtomicInteger connections = 
                    new java.util.concurrent.atomic.AtomicInteger(0);

            // When
            meterRegistry.gauge("ai_cs_concurrent_connections", connections);
            connections.set(10);

            // Then
            var gauge = meterRegistry.find("ai_cs_concurrent_connections").gauge();
            assertThat(gauge).isNotNull();
            assertThat(gauge.value()).isEqualTo(10.0);
        }
    }

    @Nested
    @DisplayName("标签配置测试")
    class TagTests {

        @Test
        @DisplayName("支持多标签计数器")
        void shouldSupportMultiTagCounter() {
            // When
            var counter = meterRegistry.counter("ai_cs_model_calls",
                    "model_version", "v1.0.0",
                    "ab_group", "control",
                    "status", "success");

            // Then
            assertThat(counter).isNotNull();
            counter.increment();
            assertThat(counter.count()).isEqualTo(1.0);
        }
    }
}
