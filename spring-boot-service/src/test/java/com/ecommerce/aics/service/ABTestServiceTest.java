package com.ecommerce.aics.service;

import com.ecommerce.aics.config.ABTestConfig;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A/B测试服务单元测试
 * 
 * 测试场景：
 * 1. 哈希分流一致性
 * 2. 白名单/黑名单强制分流
 * 3. 流量比例控制
 * 4. 指标上报
 */
@DisplayName("ABTestService 单元测试")
class ABTestServiceTest {

    private ABTestService abTestService;
    private ABTestConfig abTestConfig;
    private MeterRegistry meterRegistry;

    @BeforeEach
    void setUp() {
        abTestConfig = new ABTestConfig();
        abTestConfig.setEnabled(true);
        abTestConfig.setDefaultModelVersion("v1.0.0");
        abTestConfig.setChallengerModelVersion("v1.1.0");
        abTestConfig.setChallengerTrafficPercent(30);
        abTestConfig.setModelEndpoints(Map.of(
                "v1.0.0", "ai-cs-model-baseline",
                "v1.1.0", "ai-cs-model-challenger"
        ));
        abTestConfig.setWhitelistUserIds(Set.of());
        abTestConfig.setBlacklistUserIds(Set.of());
        
        meterRegistry = new SimpleMeterRegistry();
        abTestService = new ABTestService(abTestConfig, meterRegistry);
    }

    @Nested
    @DisplayName("哈希分流测试")
    class HashRoutingTests {

        @Test
        @DisplayName("同一用户ID应始终分流到相同分组")
        void sameUserShouldAlwaysRouteToSameGroup() {
            String userId = "test-user-123";
            
            ABTestService.ABTestResult firstResult = abTestService.routeRequest(userId);
            
            // 多次请求验证一致性
            for (int i = 0; i < 100; i++) {
                ABTestService.ABTestResult result = abTestService.routeRequest(userId);
                assertThat(result.group()).isEqualTo(firstResult.group());
                assertThat(result.modelVersion()).isEqualTo(firstResult.modelVersion());
            }
        }

        @Test
        @DisplayName("流量应按比例分配")
        void trafficShouldBeDistributedByPercent() {
            int challengerCount = 0;
            int totalUsers = 10000;
            
            for (int i = 0; i < totalUsers; i++) {
                ABTestService.ABTestResult result = abTestService.routeRequest("user-" + i);
                if ("challenger".equals(result.group())) {
                    challengerCount++;
                }
            }
            
            // 30%的流量应该分配到挑战者组，允许5%的误差
            double actualPercent = (double) challengerCount / totalUsers * 100;
            assertThat(actualPercent).isBetween(25.0, 35.0);
        }

        @ParameterizedTest
        @ValueSource(strings = {"user-abc", "user-xyz", "user-123", "user-特殊字符"})
        @DisplayName("各种用户ID格式应正常处理")
        void shouldHandleVariousUserIdFormats(String userId) {
            ABTestService.ABTestResult result = abTestService.routeRequest(userId);
            
            assertThat(result).isNotNull();
            assertThat(result.group()).isIn("baseline", "challenger");
            assertThat(result.modelVersion()).isIn("v1.0.0", "v1.1.0");
        }
    }

    @Nested
    @DisplayName("白名单/黑名单测试")
    class WhitelistBlacklistTests {

        @Test
        @DisplayName("白名单用户应强制使用挑战者模型")
        void whitelistUserShouldUseChallenger() {
            abTestConfig.setWhitelistUserIds(Set.of("vip-user-001"));
            abTestService = new ABTestService(abTestConfig, meterRegistry);
            
            ABTestService.ABTestResult result = abTestService.routeRequest("vip-user-001");
            
            assertThat(result.group()).isEqualTo("challenger");
            assertThat(result.modelVersion()).isEqualTo("v1.1.0");
            assertThat(result.isWhitelisted()).isTrue();
            assertThat(result.isBlacklisted()).isFalse();
        }

        @Test
        @DisplayName("黑名单用户应强制使用基线模型")
        void blacklistUserShouldUseBaseline() {
            abTestConfig.setBlacklistUserIds(Set.of("blocked-user-001"));
            abTestService = new ABTestService(abTestConfig, meterRegistry);
            
            ABTestService.ABTestResult result = abTestService.routeRequest("blocked-user-001");
            
            assertThat(result.group()).isEqualTo("baseline");
            assertThat(result.modelVersion()).isEqualTo("v1.0.0");
            assertThat(result.isWhitelisted()).isFalse();
            assertThat(result.isBlacklisted()).isTrue();
        }

        @Test
        @DisplayName("白名单优先级应高于黑名单")
        void whitelistShouldTakePrecedenceOverBlacklist() {
            String userId = "special-user";
            abTestConfig.setWhitelistUserIds(Set.of(userId));
            abTestConfig.setBlacklistUserIds(Set.of(userId));
            abTestService = new ABTestService(abTestConfig, meterRegistry);
            
            ABTestService.ABTestResult result = abTestService.routeRequest(userId);
            
            // 白名单优先
            assertThat(result.group()).isEqualTo("challenger");
            assertThat(result.isWhitelisted()).isTrue();
        }
    }

    @Nested
    @DisplayName("A/B测试开关测试")
    class EnabledDisabledTests {

        @Test
        @DisplayName("禁用A/B测试时应全部使用基线模型")
        void disabledABTestShouldUseBaseline() {
            abTestConfig.setEnabled(false);
            abTestService = new ABTestService(abTestConfig, meterRegistry);
            
            // 测试多个用户
            for (int i = 0; i < 100; i++) {
                ABTestService.ABTestResult result = abTestService.routeRequest("user-" + i);
                assertThat(result.group()).isEqualTo("baseline");
                assertThat(result.modelVersion()).isEqualTo("v1.0.0");
            }
        }

        @Test
        @DisplayName("禁用A/B测试时白名单应失效")
        void disabledABTestShouldIgnoreWhitelist() {
            abTestConfig.setEnabled(false);
            abTestConfig.setWhitelistUserIds(Set.of("vip-user"));
            abTestService = new ABTestService(abTestConfig, meterRegistry);
            
            ABTestService.ABTestResult result = abTestService.routeRequest("vip-user");
            
            assertThat(result.group()).isEqualTo("baseline");
        }
    }

    @Nested
    @DisplayName("流量比例配置测试")
    class TrafficPercentTests {

        @Test
        @DisplayName("0%流量应全部分配到基线组")
        void zeroPercentShouldAllGoToBaseline() {
            abTestConfig.setChallengerTrafficPercent(0);
            abTestService = new ABTestService(abTestConfig, meterRegistry);
            
            for (int i = 0; i < 100; i++) {
                ABTestService.ABTestResult result = abTestService.routeRequest("user-" + i);
                assertThat(result.group()).isEqualTo("baseline");
            }
        }

        @Test
        @DisplayName("100%流量应全部分配到挑战者组")
        void hundredPercentShouldAllGoToChallenger() {
            abTestConfig.setChallengerTrafficPercent(100);
            abTestService = new ABTestService(abTestConfig, meterRegistry);
            
            for (int i = 0; i < 100; i++) {
                ABTestService.ABTestResult result = abTestService.routeRequest("user-" + i);
                assertThat(result.group()).isEqualTo("challenger");
            }
        }
    }

    @Nested
    @DisplayName("配置摘要测试")
    class ConfigSummaryTests {

        @Test
        @DisplayName("应正确生成配置摘要")
        void shouldGenerateCorrectConfigSummary() {
            String summary = abTestService.getConfigSummary();
            
            assertThat(summary)
                    .contains("启用")
                    .contains("v1.0.0")
                    .contains("v1.1.0")
                    .contains("70%")
                    .contains("30%");
        }

        @Test
        @DisplayName("禁用状态应显示在摘要中")
        void disabledStatusShouldShowInSummary() {
            abTestConfig.setEnabled(false);
            abTestService = new ABTestService(abTestConfig, meterRegistry);
            
            String summary = abTestService.getConfigSummary();
            
            assertThat(summary).contains("禁用");
        }
    }

    @Nested
    @DisplayName("指标上报测试")
    class MetricsTests {

        @Test
        @DisplayName("应记录A/B分流指标")
        void shouldRecordRoutingMetrics() {
            // 执行多次分流
            for (int i = 0; i < 10; i++) {
                abTestService.routeRequest("user-" + i);
            }
            
            // 验证指标已记录
            double totalCount = meterRegistry.get("ai_cs_ab_test_routing")
                    .counters()
                    .stream()
                    .mapToDouble(c -> c.count())
                    .sum();
            
            assertThat(totalCount).isEqualTo(10.0);
        }
    }
}
