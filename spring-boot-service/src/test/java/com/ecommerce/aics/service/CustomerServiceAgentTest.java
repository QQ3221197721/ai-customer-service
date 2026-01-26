package com.ecommerce.aics.service;

import com.ecommerce.aics.dto.CustomerMessageRequest;
import com.ecommerce.aics.dto.CustomerMessageResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import software.amazon.awssdk.core.SdkBytes;
import software.amazon.awssdk.services.sagemakerruntime.SageMakerRuntimeClient;
import software.amazon.awssdk.services.sagemakerruntime.model.InvokeEndpointRequest;
import software.amazon.awssdk.services.sagemakerruntime.model.InvokeEndpointResponse;
import software.amazon.awssdk.services.sagemakerruntime.model.SageMakerRuntimeException;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * CustomerServiceAgent 单元测试
 * 
 * 测试场景：
 * 1. 正常消息处理流程
 * 2. A/B测试分流验证
 * 3. 转人工逻辑判断
 * 4. SageMaker调用失败降级
 * 5. 快捷操作生成
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("AI客服Agent测试")
class CustomerServiceAgentTest {

    @Mock
    private ABTestService abTestService;

    @Mock
    private SageMakerRuntimeClient sageMakerClient;

    private MeterRegistry meterRegistry;
    private ObjectMapper objectMapper;
    private CustomerServiceAgent customerServiceAgent;

    @BeforeEach
    void setUp() {
        meterRegistry = new SimpleMeterRegistry();
        objectMapper = new ObjectMapper();
        customerServiceAgent = new CustomerServiceAgent(
                abTestService,
                sageMakerClient,
                meterRegistry,
                objectMapper
        );
    }

    @Nested
    @DisplayName("正常处理流程测试")
    class NormalProcessingTests {

        @Test
        @DisplayName("高置信度订单查询 - AI直接解决")
        void shouldResolveHighConfidenceOrderQuery() {
            // Given
            CustomerMessageRequest request = createRequest("user123", "我的订单什么时候发货？");
            mockABTestResult("user123", "control", "v1.0", "endpoint-control");
            mockSageMakerResponse("""
                {
                    "reply": "您的订单预计明天发货，请耐心等待。",
                    "intent_category": "order",
                    "intent_sub_category": "shipping_query",
                    "confidence": 0.95,
                    "sentiment": "neutral"
                }
                """);

            // When
            CustomerMessageResponse response = customerServiceAgent.processMessage(request);

            // Then
            assertThat(response.getReply()).contains("明天发货");
            assertThat(response.getIntent().getCategory()).isEqualTo("order");
            assertThat(response.getConfidence()).isEqualTo(0.95);
            assertThat(response.isNeedEscalation()).isFalse();
            assertThat(response.getModelVersion()).isEqualTo("v1.0");
            assertThat(response.getAbTestGroup()).isEqualTo("control");
        }

        @Test
        @DisplayName("商品咨询 - 返回商品相关快捷操作")
        void shouldReturnProductQuickActionsForProductQuery() {
            // Given
            CustomerMessageRequest request = createRequest("user456", "这个商品有什么颜色？");
            mockABTestResult("user456", "treatment", "v2.0", "endpoint-treatment");
            mockSageMakerResponse("""
                {
                    "reply": "这款商品有红色、蓝色和黑色三种颜色可选。",
                    "intent_category": "product",
                    "intent_sub_category": "product_info",
                    "confidence": 0.88,
                    "sentiment": "positive"
                }
                """);

            // When
            CustomerMessageResponse response = customerServiceAgent.processMessage(request);

            // Then
            assertThat(response.isNeedEscalation()).isFalse();
            assertThat(response.getQuickActions()).isNotEmpty();
            assertThat(response.getQuickActions())
                    .anyMatch(action -> "view_product".equals(action.getActionType()));
        }

        @Test
        @DisplayName("退款申请 - 返回退款相关快捷操作")
        void shouldReturnRefundQuickActionsForRefundQuery() {
            // Given
            CustomerMessageRequest request = createRequest("user789", "我想退款");
            mockABTestResult("user789", "control", "v1.0", "endpoint-control");
            mockSageMakerResponse("""
                {
                    "reply": "好的，我来帮您处理退款申请。",
                    "intent_category": "refund",
                    "intent_sub_category": "refund_apply",
                    "confidence": 0.92,
                    "sentiment": "neutral"
                }
                """);

            // When
            CustomerMessageResponse response = customerServiceAgent.processMessage(request);

            // Then
            assertThat(response.getQuickActions())
                    .anyMatch(action -> "apply_refund".equals(action.getActionType()));
        }
    }

    @Nested
    @DisplayName("转人工逻辑测试")
    class EscalationTests {

        @Test
        @DisplayName("置信度低于阈值 - 转人工")
        void shouldEscalateWhenConfidenceBelowThreshold() {
            // Given
            CustomerMessageRequest request = createRequest("user111", "不太清楚的问题");
            mockABTestResult("user111", "control", "v1.0", "endpoint-control");
            mockSageMakerResponse("""
                {
                    "reply": "您好，请问具体是什么问题？",
                    "intent_category": "unknown",
                    "intent_sub_category": "unclear",
                    "confidence": 0.45,
                    "sentiment": "neutral"
                }
                """);

            // When
            CustomerMessageResponse response = customerServiceAgent.processMessage(request);

            // Then
            assertThat(response.isNeedEscalation()).isTrue();
            assertThat(response.getEscalationReason()).contains("置信度");
        }

        @Test
        @DisplayName("投诉意图 - 转人工")
        void shouldEscalateForComplaintIntent() {
            // Given
            CustomerMessageRequest request = createRequest("user222", "我要投诉！");
            mockABTestResult("user222", "control", "v1.0", "endpoint-control");
            mockSageMakerResponse("""
                {
                    "reply": "非常抱歉给您带来不好的体验。",
                    "intent_category": "service",
                    "intent_sub_category": "complaint",
                    "confidence": 0.95,
                    "sentiment": "negative"
                }
                """);

            // When
            CustomerMessageResponse response = customerServiceAgent.processMessage(request);

            // Then
            assertThat(response.isNeedEscalation()).isTrue();
            assertThat(response.getEscalationReason()).contains("敏感");
        }

        @Test
        @DisplayName("退款纠纷意图 - 转人工")
        void shouldEscalateForRefundDispute() {
            // Given
            CustomerMessageRequest request = createRequest("user333", "退款纠纷");
            mockABTestResult("user333", "treatment", "v2.0", "endpoint-treatment");
            mockSageMakerResponse("""
                {
                    "reply": "理解您的情况，我们会尽快处理。",
                    "intent_category": "refund",
                    "intent_sub_category": "refund_dispute",
                    "confidence": 0.90,
                    "sentiment": "negative"
                }
                """);

            // When
            CustomerMessageResponse response = customerServiceAgent.processMessage(request);

            // Then
            assertThat(response.isNeedEscalation()).isTrue();
        }

        @Test
        @DisplayName("负面情绪+中等置信度 - 转人工")
        void shouldEscalateForNegativeSentimentWithMediumConfidence() {
            // Given
            CustomerMessageRequest request = createRequest("user444", "服务太差了");
            mockABTestResult("user444", "control", "v1.0", "endpoint-control");
            mockSageMakerResponse("""
                {
                    "reply": "非常抱歉，我们会改进。",
                    "intent_category": "service",
                    "intent_sub_category": "feedback",
                    "confidence": 0.80,
                    "sentiment": "negative"
                }
                """);

            // When
            CustomerMessageResponse response = customerServiceAgent.processMessage(request);

            // Then
            assertThat(response.isNeedEscalation()).isTrue();
            assertThat(response.getEscalationReason()).contains("情绪");
        }

        @Test
        @DisplayName("负面情绪+高置信度 - 不转人工")
        void shouldNotEscalateForNegativeSentimentWithHighConfidence() {
            // Given
            CustomerMessageRequest request = createRequest("user555", "有点失望");
            mockABTestResult("user555", "control", "v1.0", "endpoint-control");
            mockSageMakerResponse("""
                {
                    "reply": "非常抱歉，我来帮您解决。",
                    "intent_category": "service",
                    "intent_sub_category": "general",
                    "confidence": 0.92,
                    "sentiment": "negative"
                }
                """);

            // When
            CustomerMessageResponse response = customerServiceAgent.processMessage(request);

            // Then
            assertThat(response.isNeedEscalation()).isFalse();
        }
    }

    @Nested
    @DisplayName("降级处理测试")
    class FallbackTests {

        @Test
        @DisplayName("SageMaker调用失败 - 降级响应并转人工")
        void shouldFallbackWhenSageMakerFails() {
            // Given
            CustomerMessageRequest request = createRequest("user666", "查询问题");
            mockABTestResult("user666", "control", "v1.0", "endpoint-control");
            when(sageMakerClient.invokeEndpoint(any(InvokeEndpointRequest.class)))
                    .thenThrow(SageMakerRuntimeException.builder()
                            .message("Service unavailable")
                            .build());

            // When
            CustomerMessageResponse response = customerServiceAgent.processMessage(request);

            // Then
            assertThat(response.getReply()).contains("抱歉");
            assertThat(response.isNeedEscalation()).isTrue();
            assertThat(response.getConfidence()).isEqualTo(0.0);
        }

        @Test
        @DisplayName("JSON解析失败 - 降级响应")
        void shouldFallbackWhenJsonParsingFails() {
            // Given
            CustomerMessageRequest request = createRequest("user777", "测试问题");
            mockABTestResult("user777", "control", "v1.0", "endpoint-control");
            mockSageMakerResponse("invalid json response");

            // When
            CustomerMessageResponse response = customerServiceAgent.processMessage(request);

            // Then
            assertThat(response.isNeedEscalation()).isTrue();
        }
    }

    @Nested
    @DisplayName("A/B测试分流测试")
    class ABTestRoutingTests {

        @Test
        @DisplayName("Control组使用正确的端点")
        void shouldUseControlEndpoint() {
            // Given
            CustomerMessageRequest request = createRequest("userControl", "问题");
            mockABTestResult("userControl", "control", "v1.0", "endpoint-control-v1");
            mockSageMakerResponse(createValidResponse());

            // When
            customerServiceAgent.processMessage(request);

            // Then
            verify(sageMakerClient).invokeEndpoint(argThat(req -> 
                    req.endpointName().equals("endpoint-control-v1")));
        }

        @Test
        @DisplayName("Treatment组使用正确的端点")
        void shouldUseTreatmentEndpoint() {
            // Given
            CustomerMessageRequest request = createRequest("userTreatment", "问题");
            mockABTestResult("userTreatment", "treatment", "v2.0", "endpoint-treatment-v2");
            mockSageMakerResponse(createValidResponse());

            // When
            customerServiceAgent.processMessage(request);

            // Then
            verify(sageMakerClient).invokeEndpoint(argThat(req -> 
                    req.endpointName().equals("endpoint-treatment-v2")));
        }
    }

    @Nested
    @DisplayName("指标记录测试")
    class MetricsTests {

        @Test
        @DisplayName("成功处理应记录请求指标")
        void shouldRecordRequestMetrics() {
            // Given
            CustomerMessageRequest request = createRequest("userMetrics", "测试");
            mockABTestResult("userMetrics", "control", "v1.0", "endpoint");
            mockSageMakerResponse(createValidResponse());

            // When
            customerServiceAgent.processMessage(request);

            // Then
            assertThat(meterRegistry.find("ai_cs_requests_total").counter()).isNotNull();
        }

        @Test
        @DisplayName("AI解决应记录resolved指标")
        void shouldRecordResolvedMetrics() {
            // Given
            CustomerMessageRequest request = createRequest("userResolved", "订单查询");
            mockABTestResult("userResolved", "control", "v1.0", "endpoint");
            mockSageMakerResponse("""
                {
                    "reply": "查询结果",
                    "intent_category": "order",
                    "intent_sub_category": "query",
                    "confidence": 0.95,
                    "sentiment": "neutral"
                }
                """);

            // When
            customerServiceAgent.processMessage(request);

            // Then
            assertThat(meterRegistry.find("ai_cs_resolved_total").counter()).isNotNull();
        }

        @Test
        @DisplayName("转人工应记录escalated指标")
        void shouldRecordEscalatedMetrics() {
            // Given
            CustomerMessageRequest request = createRequest("userEscalated", "投诉");
            mockABTestResult("userEscalated", "control", "v1.0", "endpoint");
            mockSageMakerResponse("""
                {
                    "reply": "抱歉",
                    "intent_category": "service",
                    "intent_sub_category": "complaint",
                    "confidence": 0.90,
                    "sentiment": "negative"
                }
                """);

            // When
            customerServiceAgent.processMessage(request);

            // Then
            assertThat(meterRegistry.find("ai_cs_escalated_total").counter()).isNotNull();
        }
    }

    // ========== 辅助方法 ==========

    private CustomerMessageRequest createRequest(String userId, String message) {
        return CustomerMessageRequest.builder()
                .userId(userId)
                .sessionId("session-" + userId)
                .message(message)
                .channel("web")
                .build();
    }

    private void mockABTestResult(String userId, String group, String version, String endpoint) {
        when(abTestService.routeRequest(userId))
                .thenReturn(new ABTestService.ABTestResult(group, version, endpoint));
    }

    private void mockSageMakerResponse(String jsonResponse) {
        InvokeEndpointResponse response = InvokeEndpointResponse.builder()
                .body(SdkBytes.fromString(jsonResponse, StandardCharsets.UTF_8))
                .build();
        when(sageMakerClient.invokeEndpoint(any(InvokeEndpointRequest.class)))
                .thenReturn(response);
    }

    private String createValidResponse() {
        return """
            {
                "reply": "测试回复",
                "intent_category": "general",
                "intent_sub_category": "query",
                "confidence": 0.85,
                "sentiment": "neutral"
            }
            """;
    }
}
