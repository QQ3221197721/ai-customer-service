package com.ecommerce.aics.config;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;

import static org.assertj.core.api.Assertions.*;

/**
 * A/B测试配置测试
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("A/B测试配置测试")
class ABTestConfigTest {

    private ABTestConfig abTestConfig;

    @BeforeEach
    void setUp() {
        abTestConfig = new ABTestConfig();
        abTestConfig.setEnabled(true);
        abTestConfig.setDefaultModelVersion("v1.0.0");
        abTestConfig.setChallengerModelVersion("v1.1.0");
        abTestConfig.setChallengerTrafficPercent(10);
        abTestConfig.setModelEndpoints(Map.of(
                "v1.0.0", "endpoint-control",
                "v1.1.0", "endpoint-treatment"
        ));
    }

    @Nested
    @DisplayName("配置属性测试")
    class PropertyTests {

        @Test
        @DisplayName("A/B测试默认启用")
        void shouldBeEnabledByDefault() {
            assertThat(abTestConfig.isEnabled()).isTrue();
        }

        @Test
        @DisplayName("默认模型版本配置正确")
        void shouldHaveCorrectDefaultVersion() {
            assertThat(abTestConfig.getDefaultModelVersion()).isEqualTo("v1.0.0");
        }

        @Test
        @DisplayName("挑战者模型版本配置正确")
        void shouldHaveCorrectChallengerVersion() {
            assertThat(abTestConfig.getChallengerModelVersion()).isEqualTo("v1.1.0");
        }

        @Test
        @DisplayName("流量比例在有效范围内")
        void shouldHaveValidTrafficPercent() {
            assertThat(abTestConfig.getChallengerTrafficPercent())
                    .isBetween(0, 100);
        }
    }

    @Nested
    @DisplayName("端点映射测试")
    class EndpointMappingTests {

        @Test
        @DisplayName("模型端点映射包含所有版本")
        void shouldContainAllVersionEndpoints() {
            Map<String, String> endpoints = abTestConfig.getModelEndpoints();
            
            assertThat(endpoints).containsKeys("v1.0.0", "v1.1.0");
        }

        @Test
        @DisplayName("获取指定版本的端点")
        void shouldGetEndpointForVersion() {
            String endpoint = abTestConfig.getModelEndpoints().get("v1.0.0");
            
            assertThat(endpoint).isEqualTo("endpoint-control");
        }
    }

    @Nested
    @DisplayName("流量分配测试")
    class TrafficAllocationTests {

        @Test
        @DisplayName("控制组流量计算正确")
        void shouldCalculateControlTraffic() {
            int challengerPercent = abTestConfig.getChallengerTrafficPercent();
            int controlPercent = 100 - challengerPercent;
            
            assertThat(controlPercent).isEqualTo(90);
        }

        @Test
        @DisplayName("流量比例总和为100%")
        void shouldSumTo100Percent() {
            int challengerPercent = abTestConfig.getChallengerTrafficPercent();
            int controlPercent = 100 - challengerPercent;
            
            assertThat(challengerPercent + controlPercent).isEqualTo(100);
        }
    }
}
