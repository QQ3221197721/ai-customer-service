package com.ecommerce.aics.controller;

import com.ecommerce.aics.dto.CustomerMessageRequest;
import com.ecommerce.aics.dto.CustomerMessageResponse;
import com.ecommerce.aics.service.ABTestService;
import com.ecommerce.aics.service.CustomerServiceAgent;
import com.ecommerce.aics.service.MetricsReportService;
import io.micrometer.core.annotation.Timed;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * AI客服API控制器
 * 
 * 核心接口：
 * - POST /api/v1/chat: 处理用户消息
 * - GET /api/v1/stats: 获取实时统计
 * - GET /api/v1/ab-test/config: 获取A/B测试配置
 */
@Slf4j
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class CustomerServiceController {

    private final CustomerServiceAgent customerServiceAgent;
    private final ABTestService abTestService;
    private final MetricsReportService metricsReportService;

    /**
     * 处理用户消息
     * 
     * 请求示例：
     * POST /api/v1/chat
     * {
     *   "userId": "user123",
     *   "sessionId": "session456",
     *   "message": "我的订单什么时候发货？",
     *   "channel": "app",
     *   "orderId": "ORDER789"
     * }
     */
    @PostMapping("/chat")
    @Timed(value = "ai_cs_chat_endpoint", description = "聊天接口响应时间")
    public ResponseEntity<CustomerMessageResponse> chat(
            @Valid @RequestBody CustomerMessageRequest request) {
        
        log.info("收到用户消息: userId={}, sessionId={}, messageLength={}", 
                request.getUserId(), 
                request.getSessionId(), 
                request.getMessage().length());

        // 设置请求时间戳
        if (request.getTimestamp() == null) {
            request.setTimestamp(System.currentTimeMillis());
        }

        // 处理消息
        CustomerMessageResponse response = customerServiceAgent.processMessage(request);

        log.info("响应完成: userId={}, modelVersion={}, needEscalation={}, responseTimeMs={}", 
                request.getUserId(),
                response.getModelVersion(),
                response.isNeedEscalation(),
                response.getResponseTimeMs());

        return ResponseEntity.ok(response);
    }

    /**
     * 获取实时统计数据
     */
    @GetMapping("/stats")
    public ResponseEntity<Map<String, Object>> getStats() {
        return ResponseEntity.ok(metricsReportService.getStatsSummary());
    }

    /**
     * 获取A/B测试配置
     */
    @GetMapping("/ab-test/config")
    public ResponseEntity<Map<String, Object>> getABTestConfig() {
        return ResponseEntity.ok(Map.of(
                "summary", abTestService.getConfigSummary(),
                "status", "active"
        ));
    }

    /**
     * 测试A/B分流结果
     */
    @GetMapping("/ab-test/route/{userId}")
    public ResponseEntity<ABTestService.ABTestResult> testRouting(
            @PathVariable String userId) {
        return ResponseEntity.ok(abTestService.routeRequest(userId));
    }

    /**
     * 健康检查
     */
    @GetMapping("/health")
    public ResponseEntity<Map<String, String>> health() {
        return ResponseEntity.ok(Map.of(
                "status", "UP",
                "service", "ai-customer-service",
                "timestamp", java.time.Instant.now().toString()
        ));
    }
}
