package com.ecommerce.aics.service;

import com.ecommerce.aics.dto.CustomerMessageRequest;
import com.ecommerce.aics.dto.CustomerMessageResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.core.SdkBytes;
import software.amazon.awssdk.services.sagemakerruntime.SageMakerRuntimeClient;
import software.amazon.awssdk.services.sagemakerruntime.model.InvokeEndpointRequest;
import software.amazon.awssdk.services.sagemakerruntime.model.InvokeEndpointResponse;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * AI客服核心服务
 * 
 * 核心职责：
 * 1. 调用SageMaker进行意图分类和回复生成
 * 2. 结合A/B测试进行模型路由
 * 3. 记录关键业务指标
 * 4. 判断是否需要转人工
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CustomerServiceAgent {

    private final ABTestService abTestService;
    private final SageMakerRuntimeClient sageMakerClient;
    private final MeterRegistry meterRegistry;
    private final ObjectMapper objectMapper;

    // 置信度阈值，低于此值转人工
    private static final double CONFIDENCE_THRESHOLD = 0.7;
    
    // 需要转人工的意图类型
    private static final List<String> ESCALATION_INTENTS = List.of(
            "complaint", "refund_dispute", "legal_issue", "emergency"
    );

    /**
     * 处理用户消息
     * 
     * @param request 用户消息请求
     * @return AI响应
     */
    public CustomerMessageResponse processMessage(CustomerMessageRequest request) {
        long startTime = System.currentTimeMillis();
        
        // 1. A/B测试分流
        ABTestService.ABTestResult abResult = abTestService.routeRequest(request.getUserId());
        log.info("用户 {} 分流到 {} 组, 使用端点: {}", 
                request.getUserId(), abResult.group(), abResult.endpointName());

        // 2. 调用SageMaker模型推理
        Timer.Sample sample = Timer.start(meterRegistry);
        ModelInferenceResult inferenceResult = invokeModel(request, abResult.endpointName());
        sample.stop(Timer.builder("ai_cs_inference_duration")
                .tag("model_version", abResult.modelVersion())
                .tag("group", abResult.group())
                .register(meterRegistry));

        // 3. 判断是否需要转人工
        boolean needEscalation = shouldEscalate(inferenceResult);
        String escalationReason = needEscalation ? 
                determineEscalationReason(inferenceResult) : null;

        // 4. 记录业务指标
        recordBusinessMetrics(abResult, inferenceResult, needEscalation);

        // 5. 构建响应
        long responseTime = System.currentTimeMillis() - startTime;
        
        return CustomerMessageResponse.builder()
                .sessionId(request.getSessionId())
                .reply(inferenceResult.reply())
                .intent(CustomerMessageResponse.IntentResult.builder()
                        .category(inferenceResult.intentCategory())
                        .subCategory(inferenceResult.intentSubCategory())
                        .score(inferenceResult.confidence())
                        .build())
                .needEscalation(needEscalation)
                .escalationReason(escalationReason)
                .confidence(inferenceResult.confidence())
                .quickActions(generateQuickActions(inferenceResult))
                .responseTimeMs(responseTime)
                .modelVersion(abResult.modelVersion())
                .abTestGroup(abResult.group())
                .build();
    }

    /**
     * 调用SageMaker模型推理
     */
    private ModelInferenceResult invokeModel(CustomerMessageRequest request, String endpointName) {
        try {
            // 构建推理请求
            Map<String, Object> payload = Map.of(
                    "text", request.getMessage(),
                    "session_id", request.getSessionId(),
                    "user_id", request.getUserId(),
                    "context", Map.of(
                            "order_id", request.getOrderId() != null ? request.getOrderId() : "",
                            "product_id", request.getProductId() != null ? request.getProductId() : "",
                            "channel", request.getChannel() != null ? request.getChannel() : "web"
                    )
            );

            String payloadJson = objectMapper.writeValueAsString(payload);

            InvokeEndpointRequest invokeRequest = InvokeEndpointRequest.builder()
                    .endpointName(endpointName)
                    .contentType("application/json")
                    .accept("application/json")
                    .body(SdkBytes.fromString(payloadJson, StandardCharsets.UTF_8))
                    .build();

            InvokeEndpointResponse response = sageMakerClient.invokeEndpoint(invokeRequest);
            String responseBody = response.body().asUtf8String();
            
            // 解析模型响应
            JsonNode responseJson = objectMapper.readTree(responseBody);
            
            return new ModelInferenceResult(
                    responseJson.path("reply").asText(),
                    responseJson.path("intent_category").asText(),
                    responseJson.path("intent_sub_category").asText(),
                    responseJson.path("confidence").asDouble(),
                    responseJson.path("sentiment").asText()
            );
            
        } catch (Exception e) {
            log.error("模型推理失败: {}", e.getMessage(), e);
            // 降级处理：返回默认响应并标记需要转人工
            return new ModelInferenceResult(
                    "抱歉，系统正在处理中，请稍候或联系人工客服。",
                    "unknown",
                    "system_error",
                    0.0,
                    "neutral"
            );
        }
    }

    /**
     * 判断是否需要转人工
     */
    private boolean shouldEscalate(ModelInferenceResult result) {
        // 置信度低于阈值
        if (result.confidence() < CONFIDENCE_THRESHOLD) {
            return true;
        }
        // 敏感意图类型
        if (ESCALATION_INTENTS.contains(result.intentSubCategory())) {
            return true;
        }
        // 负面情绪
        if ("negative".equals(result.sentiment()) && result.confidence() < 0.85) {
            return true;
        }
        return false;
    }

    /**
     * 确定转人工原因
     */
    private String determineEscalationReason(ModelInferenceResult result) {
        if (result.confidence() < CONFIDENCE_THRESHOLD) {
            return "置信度不足，需人工确认";
        }
        if (ESCALATION_INTENTS.contains(result.intentSubCategory())) {
            return "敏感业务类型，需人工处理";
        }
        if ("negative".equals(result.sentiment())) {
            return "用户情绪负面，建议人工安抚";
        }
        return "系统建议转人工";
    }

    /**
     * 生成快捷操作
     */
    private List<CustomerMessageResponse.QuickAction> generateQuickActions(ModelInferenceResult result) {
        return switch (result.intentCategory()) {
            case "order" -> List.of(
                    CustomerMessageResponse.QuickAction.builder()
                            .actionType("view_order")
                            .label("查看订单详情")
                            .actionUrl("/orders/detail")
                            .build(),
                    CustomerMessageResponse.QuickAction.builder()
                            .actionType("track_delivery")
                            .label("追踪物流")
                            .actionUrl("/orders/tracking")
                            .build()
            );
            case "product" -> List.of(
                    CustomerMessageResponse.QuickAction.builder()
                            .actionType("view_product")
                            .label("查看商品")
                            .actionUrl("/products/detail")
                            .build()
            );
            case "refund" -> List.of(
                    CustomerMessageResponse.QuickAction.builder()
                            .actionType("apply_refund")
                            .label("申请退款")
                            .actionUrl("/refund/apply")
                            .build()
            );
            default -> List.of();
        };
    }

    /**
     * 记录业务指标
     */
    private void recordBusinessMetrics(
            ABTestService.ABTestResult abResult,
            ModelInferenceResult inferenceResult,
            boolean needEscalation) {
        
        // 请求总数
        Counter.builder("ai_cs_requests_total")
                .tag("model_version", abResult.modelVersion())
                .tag("group", abResult.group())
                .tag("intent", inferenceResult.intentCategory())
                .register(meterRegistry)
                .increment();

        // AI解决 vs 转人工
        if (needEscalation) {
            Counter.builder("ai_cs_escalated_total")
                    .tag("model_version", abResult.modelVersion())
                    .tag("reason", inferenceResult.intentSubCategory())
                    .register(meterRegistry)
                    .increment();
        } else {
            Counter.builder("ai_cs_resolved_total")
                    .tag("model_version", abResult.modelVersion())
                    .tag("intent", inferenceResult.intentCategory())
                    .register(meterRegistry)
                    .increment();
        }

        // 置信度分布
        Counter.builder("ai_cs_confidence_bucket")
                .tag("bucket", getConfidenceBucket(inferenceResult.confidence()))
                .register(meterRegistry)
                .increment();
    }

    private String getConfidenceBucket(double confidence) {
        if (confidence >= 0.9) return "0.9-1.0";
        if (confidence >= 0.8) return "0.8-0.9";
        if (confidence >= 0.7) return "0.7-0.8";
        if (confidence >= 0.5) return "0.5-0.7";
        return "0.0-0.5";
    }

    /**
     * 模型推理结果
     */
    private record ModelInferenceResult(
            String reply,
            String intentCategory,
            String intentSubCategory,
            double confidence,
            String sentiment
    ) {}
}
