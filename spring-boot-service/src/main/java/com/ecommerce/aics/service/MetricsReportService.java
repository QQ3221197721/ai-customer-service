package com.ecommerce.aics.service;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 指标上报服务
 * 
 * 负责：
 * 1. 聚合业务指标
 * 2. 计算解决率等衍生指标
 * 3. 定时上报到Prometheus
 * 4. 提供实时监控数据
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MetricsReportService {

    private final MeterRegistry meterRegistry;

    // 滑动窗口计数器（1分钟窗口）
    private final Map<String, AtomicLong> windowCounters = new ConcurrentHashMap<>();
    
    // 累计计数器
    private final AtomicLong totalRequests = new AtomicLong(0);
    private final AtomicLong totalResolved = new AtomicLong(0);
    private final AtomicLong totalEscalated = new AtomicLong(0);

    /**
     * 初始化Gauge指标
     */
    @jakarta.annotation.PostConstruct
    public void initGauges() {
        // AI解决率
        Gauge.builder("ai_cs_resolution_rate", this, MetricsReportService::calculateResolutionRate)
                .description("AI直接解决率")
                .tag("service", "ai-customer-service")
                .register(meterRegistry);

        // 当前QPS
        Gauge.builder("ai_cs_current_qps", this, MetricsReportService::getCurrentQps)
                .description("当前每秒请求数")
                .tag("service", "ai-customer-service")
                .register(meterRegistry);

        // 实时并发数
        Gauge.builder("ai_cs_active_requests", this, MetricsReportService::getActiveRequests)
                .description("当前活跃请求数")
                .tag("service", "ai-customer-service")
                .register(meterRegistry);
    }

    /**
     * 记录请求
     */
    public void recordRequest(String modelVersion, String group) {
        totalRequests.incrementAndGet();
        incrementWindowCounter("requests");
        
        Counter.builder("ai_cs_requests")
                .tag("model_version", modelVersion)
                .tag("group", group)
                .tag("timestamp", getCurrentMinute())
                .register(meterRegistry)
                .increment();
    }

    /**
     * 记录AI解决
     */
    public void recordResolved(String modelVersion, String intentCategory) {
        totalResolved.incrementAndGet();
        incrementWindowCounter("resolved");
        
        Counter.builder("ai_cs_resolved")
                .tag("model_version", modelVersion)
                .tag("intent", intentCategory)
                .tag("timestamp", getCurrentMinute())
                .register(meterRegistry)
                .increment();
    }

    /**
     * 记录转人工
     */
    public void recordEscalated(String modelVersion, String reason) {
        totalEscalated.incrementAndGet();
        incrementWindowCounter("escalated");
        
        Counter.builder("ai_cs_escalated")
                .tag("model_version", modelVersion)
                .tag("reason", reason)
                .tag("timestamp", getCurrentMinute())
                .register(meterRegistry)
                .increment();
    }

    /**
     * 记录响应时间
     */
    public void recordResponseTime(long durationMs, String modelVersion) {
        Counter.builder("ai_cs_response_time_sum")
                .tag("model_version", modelVersion)
                .register(meterRegistry)
                .increment(durationMs);
    }

    /**
     * 记录模型推理时间
     */
    public void recordInferenceTime(long durationMs, String modelVersion, String group) {
        Counter.builder("ai_cs_inference_time_bucket")
                .tag("model_version", modelVersion)
                .tag("group", group)
                .tag("bucket", getLatencyBucket(durationMs))
                .register(meterRegistry)
                .increment();
    }

    /**
     * 计算AI解决率
     */
    public double calculateResolutionRate() {
        long total = totalRequests.get();
        if (total == 0) return 0.0;
        return (double) totalResolved.get() / total * 100;
    }

    /**
     * 获取当前QPS
     */
    public double getCurrentQps() {
        return windowCounters.getOrDefault("requests", new AtomicLong(0)).get() / 60.0;
    }

    /**
     * 获取活跃请求数
     */
    public double getActiveRequests() {
        return windowCounters.getOrDefault("active", new AtomicLong(0)).get();
    }

    /**
     * 获取实时统计摘要
     */
    public Map<String, Object> getStatsSummary() {
        return Map.of(
                "totalRequests", totalRequests.get(),
                "totalResolved", totalResolved.get(),
                "totalEscalated", totalEscalated.get(),
                "resolutionRate", String.format("%.2f%%", calculateResolutionRate()),
                "currentQps", String.format("%.2f", getCurrentQps()),
                "timestamp", LocalDateTime.now().toString()
        );
    }

    /**
     * 每分钟重置滑动窗口
     */
    @Scheduled(fixedRate = 60000)
    public void resetWindowCounters() {
        windowCounters.forEach((key, counter) -> {
            if (!"active".equals(key)) {
                counter.set(0);
            }
        });
        log.debug("滑动窗口计数器已重置");
    }

    /**
     * 每5分钟上报统计摘要
     */
    @Scheduled(fixedRate = 300000)
    public void reportStatsSummary() {
        Map<String, Object> summary = getStatsSummary();
        log.info("AI客服统计摘要: {}", summary);
    }

    private void incrementWindowCounter(String key) {
        windowCounters.computeIfAbsent(key, k -> new AtomicLong(0)).incrementAndGet();
    }

    private String getCurrentMinute() {
        return LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
    }

    private String getLatencyBucket(long durationMs) {
        if (durationMs < 100) return "0-100ms";
        if (durationMs < 500) return "100-500ms";
        if (durationMs < 1000) return "500-1000ms";
        if (durationMs < 3000) return "1-3s";
        return "3s+";
    }
}
