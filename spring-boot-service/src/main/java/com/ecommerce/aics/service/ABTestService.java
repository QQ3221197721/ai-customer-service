package com.ecommerce.aics.service;

import com.ecommerce.aics.config.ABTestConfig;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * A/B测试分流服务
 * 
 * 核心功能：
 * 1. 基于用户ID的一致性哈希分流，确保同一用户始终命中同一分组
 * 2. 支持白名单/黑名单强制分流
 * 3. 动态调整流量比例
 * 4. 分流指标上报
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ABTestService {

    private final ABTestConfig abTestConfig;
    private final MeterRegistry meterRegistry;

    /**
     * A/B测试分组结果
     */
    public record ABTestResult(
            String modelVersion,
            String endpointName,
            String group,           // "baseline" or "challenger"
            boolean isWhitelisted,
            boolean isBlacklisted
    ) {}

    /**
     * 根据用户ID进行A/B分流
     * 
     * @param userId 用户ID
     * @return A/B测试分组结果
     */
    public ABTestResult routeRequest(String userId) {
        // 检查是否启用A/B测试
        if (!abTestConfig.isEnabled()) {
            return createBaselineResult(false, false);
        }

        // 检查白名单 - 强制使用挑战者模型
        if (abTestConfig.getWhitelistUserIds().contains(userId)) {
            recordABMetric("challenger", "whitelist");
            return createChallengerResult(true, false);
        }

        // 检查黑名单 - 强制使用基线模型
        if (abTestConfig.getBlacklistUserIds().contains(userId)) {
            recordABMetric("baseline", "blacklist");
            return createBaselineResult(false, true);
        }

        // 基于用户ID的一致性哈希分流
        int bucket = calculateBucket(userId);
        
        if (bucket < abTestConfig.getChallengerTrafficPercent()) {
            // 命中挑战者组
            recordABMetric("challenger", "hash");
            return createChallengerResult(false, false);
        } else {
            // 命中基线组
            recordABMetric("baseline", "hash");
            return createBaselineResult(false, false);
        }
    }

    /**
     * 计算用户哈希桶 (0-99)
     * 使用MD5确保分布均匀
     */
    private int calculateBucket(String userId) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] digest = md.digest(userId.getBytes(StandardCharsets.UTF_8));
            // 取前4字节转换为正整数，然后取模100
            int hash = ((digest[0] & 0xFF) << 24) | 
                       ((digest[1] & 0xFF) << 16) | 
                       ((digest[2] & 0xFF) << 8) | 
                       (digest[3] & 0xFF);
            return Math.abs(hash % 100);
        } catch (NoSuchAlgorithmException e) {
            // fallback to hashCode
            log.warn("MD5算法不可用，使用hashCode替代", e);
            return Math.abs(userId.hashCode() % 100);
        }
    }

    /**
     * 创建基线组结果
     */
    private ABTestResult createBaselineResult(boolean isWhitelisted, boolean isBlacklisted) {
        String version = abTestConfig.getDefaultModelVersion();
        return new ABTestResult(
                version,
                abTestConfig.getEndpointForVersion(version),
                "baseline",
                isWhitelisted,
                isBlacklisted
        );
    }

    /**
     * 创建挑战者组结果
     */
    private ABTestResult createChallengerResult(boolean isWhitelisted, boolean isBlacklisted) {
        String version = abTestConfig.getChallengerModelVersion();
        return new ABTestResult(
                version,
                abTestConfig.getEndpointForVersion(version),
                "challenger",
                isWhitelisted,
                isBlacklisted
        );
    }

    /**
     * 记录A/B测试分流指标
     */
    private void recordABMetric(String group, String reason) {
        Counter.builder("ai_cs_ab_test_routing")
                .description("A/B测试分流计数")
                .tag("group", group)
                .tag("reason", reason)
                .register(meterRegistry)
                .increment();
    }

    /**
     * 获取当前A/B测试配置摘要
     */
    public String getConfigSummary() {
        return String.format(
                "A/B测试状态: %s, 基线版本: %s (%d%%), 挑战者版本: %s (%d%%)",
                abTestConfig.isEnabled() ? "启用" : "禁用",
                abTestConfig.getDefaultModelVersion(),
                100 - abTestConfig.getChallengerTrafficPercent(),
                abTestConfig.getChallengerModelVersion(),
                abTestConfig.getChallengerTrafficPercent()
        );
    }
}
