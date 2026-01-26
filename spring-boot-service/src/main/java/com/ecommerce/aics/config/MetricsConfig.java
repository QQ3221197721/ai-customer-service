package com.ecommerce.aics.config;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Prometheus指标配置
 * 用于监控AI客服服务的关键业务和技术指标
 */
@Configuration
public class MetricsConfig {

    /**
     * 请求总数计数器
     */
    @Bean
    public Counter requestCounter(MeterRegistry registry) {
        return Counter.builder("ai_cs_requests_total")
                .description("AI客服请求总数")
                .tag("service", "ai-customer-service")
                .register(registry);
    }

    /**
     * AI成功解决计数器
     */
    @Bean
    public Counter resolvedCounter(MeterRegistry registry) {
        return Counter.builder("ai_cs_resolved_total")
                .description("AI成功解决的请求数")
                .tag("service", "ai-customer-service")
                .register(registry);
    }

    /**
     * 转人工计数器
     */
    @Bean
    public Counter escalatedCounter(MeterRegistry registry) {
        return Counter.builder("ai_cs_escalated_total")
                .description("转人工处理的请求数")
                .tag("service", "ai-customer-service")
                .register(registry);
    }

    /**
     * 响应时间计时器
     */
    @Bean
    public Timer responseTimer(MeterRegistry registry) {
        return Timer.builder("ai_cs_response_duration")
                .description("AI客服响应时间")
                .tag("service", "ai-customer-service")
                .publishPercentiles(0.5, 0.95, 0.99)
                .register(registry);
    }

    /**
     * 模型推理时间计时器
     */
    @Bean
    public Timer inferenceTimer(MeterRegistry registry) {
        return Timer.builder("ai_cs_inference_duration")
                .description("模型推理时间")
                .tag("service", "ai-customer-service")
                .publishPercentiles(0.5, 0.95, 0.99)
                .register(registry);
    }
}
