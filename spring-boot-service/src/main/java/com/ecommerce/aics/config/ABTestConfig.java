package com.ecommerce.aics.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.util.Map;

/**
 * A/B测试配置
 * 支持动态流量分配和多模型版本管理
 */
@Data
@Configuration
@ConfigurationProperties(prefix = "ab-test")
public class ABTestConfig {

    /**
     * 是否启用A/B测试
     */
    private boolean enabled = true;

    /**
     * 默认模型版本（对照组）
     */
    private String defaultModelVersion = "v1.0.0";

    /**
     * 挑战者模型版本
     */
    private String challengerModelVersion = "v1.1.0";

    /**
     * 挑战者流量占比 (0-100)
     */
    private int challengerTrafficPercent = 30;

    /**
     * 模型端点映射 <版本号, SageMaker Endpoint名称>
     */
    private Map<String, String> modelEndpoints = Map.of(
            "v1.0.0", "ai-cs-model-baseline",
            "v1.1.0", "ai-cs-model-challenger"
    );

    /**
     * 灰度发布白名单用户ID（强制使用挑战者模型）
     */
    private java.util.Set<String> whitelistUserIds = java.util.Set.of();

    /**
     * 灰度发布黑名单用户ID（强制使用基线模型）
     */
    private java.util.Set<String> blacklistUserIds = java.util.Set.of();

    /**
     * 获取指定版本的端点名称
     */
    public String getEndpointForVersion(String version) {
        return modelEndpoints.getOrDefault(version, modelEndpoints.get(defaultModelVersion));
    }
}
