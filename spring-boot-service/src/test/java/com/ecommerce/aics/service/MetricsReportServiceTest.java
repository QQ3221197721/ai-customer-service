package com.ecommerce.aics.service;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.*;

/**
 * MetricsReportService 单元测试
 * 
 * 测试场景：
 * 1. 指标记录功能
 * 2. 解决率计算
 * 3. QPS计算
 * 4. 滑动窗口重置
 * 5. 并发安全性
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("指标上报服务测试")
class MetricsReportServiceTest {

    private MeterRegistry meterRegistry;
    private MetricsReportService metricsReportService;

    @BeforeEach
    void setUp() {
        meterRegistry = new SimpleMeterRegistry();
        metricsReportService = new MetricsReportService(meterRegistry);
        metricsReportService.initGauges();
    }

    @Nested
    @DisplayName("请求记录测试")
    class RequestRecordingTests {

        @Test
        @DisplayName("记录单个请求")
        void shouldRecordSingleRequest() {
            // When
            metricsReportService.recordRequest("v1.0", "control");

            // Then
            Map<String, Object> stats = metricsReportService.getStatsSummary();
            assertThat(stats.get("totalRequests")).isEqualTo(1L);
        }

        @Test
        @DisplayName("记录多个请求")
        void shouldRecordMultipleRequests() {
            // When
            for (int i = 0; i < 100; i++) {
                metricsReportService.recordRequest("v1.0", i % 2 == 0 ? "control" : "treatment");
            }

            // Then
            Map<String, Object> stats = metricsReportService.getStatsSummary();
            assertThat(stats.get("totalRequests")).isEqualTo(100L);
        }

        @Test
        @DisplayName("请求计数器在Prometheus中正确注册")
        void shouldRegisterRequestCounterInPrometheus() {
            // When
            metricsReportService.recordRequest("v2.0", "treatment");

            // Then
            assertThat(meterRegistry.find("ai_cs_requests").counter()).isNotNull();
        }
    }

    @Nested
    @DisplayName("解决率计算测试")
    class ResolutionRateTests {

        @Test
        @DisplayName("无请求时解决率为0")
        void shouldReturnZeroResolutionRateWhenNoRequests() {
            // When
            double rate = metricsReportService.calculateResolutionRate();

            // Then
            assertThat(rate).isEqualTo(0.0);
        }

        @Test
        @DisplayName("全部AI解决 - 解决率100%")
        void shouldReturnFullResolutionRate() {
            // Given
            for (int i = 0; i < 10; i++) {
                metricsReportService.recordRequest("v1.0", "control");
                metricsReportService.recordResolved("v1.0", "order");
            }

            // When
            double rate = metricsReportService.calculateResolutionRate();

            // Then
            assertThat(rate).isEqualTo(100.0);
        }

        @Test
        @DisplayName("部分转人工 - 解决率计算正确")
        void shouldCalculatePartialResolutionRate() {
            // Given: 10个请求，7个AI解决，3个转人工
            for (int i = 0; i < 10; i++) {
                metricsReportService.recordRequest("v1.0", "control");
            }
            for (int i = 0; i < 7; i++) {
                metricsReportService.recordResolved("v1.0", "order");
            }
            for (int i = 0; i < 3; i++) {
                metricsReportService.recordEscalated("v1.0", "low_confidence");
            }

            // When
            double rate = metricsReportService.calculateResolutionRate();

            // Then
            assertThat(rate).isEqualTo(70.0);
        }

        @Test
        @DisplayName("解决率格式化为百分比字符串")
        void shouldFormatResolutionRateAsPercentage() {
            // Given
            for (int i = 0; i < 3; i++) {
                metricsReportService.recordRequest("v1.0", "control");
            }
            for (int i = 0; i < 2; i++) {
                metricsReportService.recordResolved("v1.0", "product");
            }

            // When
            Map<String, Object> stats = metricsReportService.getStatsSummary();

            // Then
            assertThat(stats.get("resolutionRate")).isEqualTo("66.67%");
        }
    }

    @Nested
    @DisplayName("转人工记录测试")
    class EscalationRecordingTests {

        @Test
        @DisplayName("记录转人工原因")
        void shouldRecordEscalationWithReason() {
            // When
            metricsReportService.recordEscalated("v1.0", "complaint");
            metricsReportService.recordEscalated("v1.0", "low_confidence");
            metricsReportService.recordEscalated("v2.0", "negative_sentiment");

            // Then
            Map<String, Object> stats = metricsReportService.getStatsSummary();
            assertThat(stats.get("totalEscalated")).isEqualTo(3L);
        }

        @Test
        @DisplayName("转人工计数器在Prometheus中正确注册")
        void shouldRegisterEscalationCounterInPrometheus() {
            // When
            metricsReportService.recordEscalated("v1.0", "complaint");

            // Then
            assertThat(meterRegistry.find("ai_cs_escalated").counter()).isNotNull();
        }
    }

    @Nested
    @DisplayName("QPS计算测试")
    class QpsCalculationTests {

        @Test
        @DisplayName("无请求时QPS为0")
        void shouldReturnZeroQpsWhenNoRequests() {
            // When
            double qps = metricsReportService.getCurrentQps();

            // Then
            assertThat(qps).isEqualTo(0.0);
        }

        @Test
        @DisplayName("计算当前窗口QPS")
        void shouldCalculateCurrentWindowQps() {
            // Given: 模拟60个请求在1分钟窗口内
            for (int i = 0; i < 60; i++) {
                metricsReportService.recordRequest("v1.0", "control");
            }

            // When
            double qps = metricsReportService.getCurrentQps();

            // Then: 60请求/60秒 = 1 QPS
            assertThat(qps).isEqualTo(1.0);
        }

        @Test
        @DisplayName("QPS格式化输出")
        void shouldFormatQpsInSummary() {
            // Given
            for (int i = 0; i < 120; i++) {
                metricsReportService.recordRequest("v1.0", "control");
            }

            // When
            Map<String, Object> stats = metricsReportService.getStatsSummary();

            // Then
            assertThat(stats.get("currentQps")).isEqualTo("2.00");
        }
    }

    @Nested
    @DisplayName("响应时间记录测试")
    class ResponseTimeTests {

        @Test
        @DisplayName("记录响应时间")
        void shouldRecordResponseTime() {
            // When
            metricsReportService.recordResponseTime(150, "v1.0");
            metricsReportService.recordResponseTime(200, "v1.0");

            // Then
            assertThat(meterRegistry.find("ai_cs_response_time_sum").counter()).isNotNull();
        }

        @Test
        @DisplayName("记录推理时间分桶")
        void shouldRecordInferenceTimeWithBucket() {
            // When
            metricsReportService.recordInferenceTime(50, "v1.0", "control");   // 0-100ms
            metricsReportService.recordInferenceTime(300, "v1.0", "control");  // 100-500ms
            metricsReportService.recordInferenceTime(800, "v2.0", "treatment"); // 500-1000ms
            metricsReportService.recordInferenceTime(2000, "v2.0", "treatment"); // 1-3s
            metricsReportService.recordInferenceTime(5000, "v2.0", "treatment"); // 3s+

            // Then
            assertThat(meterRegistry.find("ai_cs_inference_time_bucket").counters()).isNotEmpty();
        }
    }

    @Nested
    @DisplayName("滑动窗口测试")
    class SlidingWindowTests {

        @Test
        @DisplayName("重置滑动窗口后QPS归零")
        void shouldResetWindowCounters() {
            // Given
            for (int i = 0; i < 100; i++) {
                metricsReportService.recordRequest("v1.0", "control");
            }
            assertThat(metricsReportService.getCurrentQps()).isGreaterThan(0);

            // When
            metricsReportService.resetWindowCounters();

            // Then
            assertThat(metricsReportService.getCurrentQps()).isEqualTo(0.0);
        }

        @Test
        @DisplayName("累计计数器不受窗口重置影响")
        void shouldNotResetTotalCounters() {
            // Given
            for (int i = 0; i < 50; i++) {
                metricsReportService.recordRequest("v1.0", "control");
            }

            // When
            metricsReportService.resetWindowCounters();

            // Then
            Map<String, Object> stats = metricsReportService.getStatsSummary();
            assertThat(stats.get("totalRequests")).isEqualTo(50L);
        }
    }

    @Nested
    @DisplayName("Gauge指标测试")
    class GaugeMetricsTests {

        @Test
        @DisplayName("解决率Gauge正确注册")
        void shouldRegisterResolutionRateGauge() {
            // Then
            Gauge gauge = meterRegistry.find("ai_cs_resolution_rate").gauge();
            assertThat(gauge).isNotNull();
        }

        @Test
        @DisplayName("QPS Gauge正确注册")
        void shouldRegisterQpsGauge() {
            // Then
            Gauge gauge = meterRegistry.find("ai_cs_current_qps").gauge();
            assertThat(gauge).isNotNull();
        }

        @Test
        @DisplayName("活跃请求Gauge正确注册")
        void shouldRegisterActiveRequestsGauge() {
            // Then
            Gauge gauge = meterRegistry.find("ai_cs_active_requests").gauge();
            assertThat(gauge).isNotNull();
        }

        @Test
        @DisplayName("Gauge值随数据更新")
        void shouldUpdateGaugeValues() {
            // Given
            Gauge resolutionGauge = meterRegistry.find("ai_cs_resolution_rate").gauge();

            // When
            for (int i = 0; i < 10; i++) {
                metricsReportService.recordRequest("v1.0", "control");
                metricsReportService.recordResolved("v1.0", "order");
            }

            // Then
            assertThat(resolutionGauge.value()).isEqualTo(100.0);
        }
    }

    @Nested
    @DisplayName("统计摘要测试")
    class StatsSummaryTests {

        @Test
        @DisplayName("摘要包含所有必要字段")
        void shouldContainAllRequiredFields() {
            // When
            Map<String, Object> stats = metricsReportService.getStatsSummary();

            // Then
            assertThat(stats).containsKeys(
                    "totalRequests",
                    "totalResolved",
                    "totalEscalated",
                    "resolutionRate",
                    "currentQps",
                    "timestamp"
            );
        }

        @Test
        @DisplayName("摘要数据准确")
        void shouldReturnAccurateSummary() {
            // Given
            for (int i = 0; i < 100; i++) {
                metricsReportService.recordRequest("v1.0", "control");
            }
            for (int i = 0; i < 80; i++) {
                metricsReportService.recordResolved("v1.0", "order");
            }
            for (int i = 0; i < 20; i++) {
                metricsReportService.recordEscalated("v1.0", "complaint");
            }

            // When
            Map<String, Object> stats = metricsReportService.getStatsSummary();

            // Then
            assertThat(stats.get("totalRequests")).isEqualTo(100L);
            assertThat(stats.get("totalResolved")).isEqualTo(80L);
            assertThat(stats.get("totalEscalated")).isEqualTo(20L);
            assertThat(stats.get("resolutionRate")).isEqualTo("80.00%");
        }
    }

    @Nested
    @DisplayName("并发安全测试")
    class ConcurrencyTests {

        @Test
        @DisplayName("多线程并发记录请求")
        void shouldHandleConcurrentRequests() throws InterruptedException {
            // Given
            int threadCount = 10;
            int requestsPerThread = 1000;
            ExecutorService executor = Executors.newFixedThreadPool(threadCount);
            CountDownLatch latch = new CountDownLatch(threadCount);

            // When
            for (int t = 0; t < threadCount; t++) {
                final int threadId = t;
                executor.submit(() -> {
                    try {
                        for (int i = 0; i < requestsPerThread; i++) {
                            metricsReportService.recordRequest("v1.0", threadId % 2 == 0 ? "control" : "treatment");
                        }
                    } finally {
                        latch.countDown();
                    }
                });
            }

            latch.await(30, TimeUnit.SECONDS);
            executor.shutdown();

            // Then
            Map<String, Object> stats = metricsReportService.getStatsSummary();
            assertThat(stats.get("totalRequests")).isEqualTo((long) threadCount * requestsPerThread);
        }

        @Test
        @DisplayName("多线程并发记录解决和转人工")
        void shouldHandleConcurrentResolvedAndEscalated() throws InterruptedException {
            // Given
            int threadCount = 8;
            int operationsPerThread = 500;
            ExecutorService executor = Executors.newFixedThreadPool(threadCount);
            CountDownLatch latch = new CountDownLatch(threadCount);

            // When
            for (int t = 0; t < threadCount; t++) {
                final int threadId = t;
                executor.submit(() -> {
                    try {
                        for (int i = 0; i < operationsPerThread; i++) {
                            metricsReportService.recordRequest("v1.0", "control");
                            if (i % 5 == 0) {
                                metricsReportService.recordEscalated("v1.0", "test");
                            } else {
                                metricsReportService.recordResolved("v1.0", "order");
                            }
                        }
                    } finally {
                        latch.countDown();
                    }
                });
            }

            latch.await(30, TimeUnit.SECONDS);
            executor.shutdown();

            // Then
            Map<String, Object> stats = metricsReportService.getStatsSummary();
            long totalRequests = (Long) stats.get("totalRequests");
            long totalResolved = (Long) stats.get("totalResolved");
            long totalEscalated = (Long) stats.get("totalEscalated");

            assertThat(totalRequests).isEqualTo((long) threadCount * operationsPerThread);
            assertThat(totalResolved + totalEscalated).isEqualTo(totalRequests);
        }
    }

    @Nested
    @DisplayName("边界条件测试")
    class EdgeCaseTests {

        @Test
        @DisplayName("处理空字符串参数")
        void shouldHandleEmptyStringParameters() {
            // When & Then - 不应抛出异常
            assertThatCode(() -> {
                metricsReportService.recordRequest("", "");
                metricsReportService.recordResolved("", "");
                metricsReportService.recordEscalated("", "");
            }).doesNotThrowAnyException();
        }

        @Test
        @DisplayName("处理负数响应时间")
        void shouldHandleNegativeResponseTime() {
            // When & Then - 不应抛出异常
            assertThatCode(() -> {
                metricsReportService.recordResponseTime(-1, "v1.0");
            }).doesNotThrowAnyException();
        }

        @Test
        @DisplayName("处理非常大的响应时间")
        void shouldHandleVeryLargeResponseTime() {
            // When & Then
            assertThatCode(() -> {
                metricsReportService.recordResponseTime(Long.MAX_VALUE, "v1.0");
                metricsReportService.recordInferenceTime(Long.MAX_VALUE, "v1.0", "control");
            }).doesNotThrowAnyException();
        }
    }
}
