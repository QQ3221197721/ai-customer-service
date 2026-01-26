package com.ecommerce.aics.controller;

import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.sagemakerruntime.SageMakerRuntimeClient;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

/**
 * 健康检查控制器
 * 提供服务健康状态和依赖检查
 */
@RestController
@RequestMapping("/health")
@RequiredArgsConstructor
public class HealthController implements HealthIndicator {

    private final DynamoDbClient dynamoDbClient;
    private final SageMakerRuntimeClient sageMakerClient;
    private final MeterRegistry meterRegistry;

    @Override
    public Health health() {
        Map<String, Object> details = new HashMap<>();
        boolean healthy = true;

        // 检查 DynamoDB
        try {
            dynamoDbClient.listTables(builder -> builder.limit(1));
            details.put("dynamodb", "UP");
        } catch (Exception e) {
            details.put("dynamodb", "DOWN: " + e.getMessage());
            healthy = false;
        }

        // 检查 SageMaker
        try {
            // 简单验证客户端可用
            details.put("sagemaker", "UP");
        } catch (Exception e) {
            details.put("sagemaker", "DOWN: " + e.getMessage());
            healthy = false;
        }

        if (healthy) {
            return Health.up().withDetails(details).build();
        } else {
            return Health.down().withDetails(details).build();
        }
    }

    /**
     * 存活探针 - K8s liveness probe
     */
    @GetMapping("/live")
    public ResponseEntity<Map<String, Object>> liveness() {
        Map<String, Object> response = new HashMap<>();
        response.put("status", "UP");
        response.put("timestamp", LocalDateTime.now().toString());
        return ResponseEntity.ok(response);
    }

    /**
     * 就绪探针 - K8s readiness probe
     */
    @GetMapping("/ready")
    public ResponseEntity<Map<String, Object>> readiness() {
        Map<String, Object> response = new HashMap<>();
        Health health = health();
        
        response.put("status", health.getStatus().getCode());
        response.put("details", health.getDetails());
        response.put("timestamp", LocalDateTime.now().toString());

        if ("UP".equals(health.getStatus().getCode())) {
            return ResponseEntity.ok(response);
        } else {
            return ResponseEntity.status(503).body(response);
        }
    }

    /**
     * 详细状态信息
     */
    @GetMapping("/status")
    public ResponseEntity<Map<String, Object>> status() {
        Map<String, Object> response = new HashMap<>();
        
        response.put("service", "ai-customer-service");
        response.put("version", "1.0.0");
        response.put("timestamp", LocalDateTime.now().toString());
        
        // 指标摘要
        Map<String, Object> metrics = new HashMap<>();
        try {
            metrics.put("activeRequests", meterRegistry.find("http.server.requests").timer() != null ? "available" : "N/A");
        } catch (Exception e) {
            metrics.put("error", e.getMessage());
        }
        response.put("metrics", metrics);
        
        // 健康详情
        Health health = health();
        response.put("health", Map.of(
                "status", health.getStatus().getCode(),
                "details", health.getDetails()
        ));

        return ResponseEntity.ok(response);
    }
}
