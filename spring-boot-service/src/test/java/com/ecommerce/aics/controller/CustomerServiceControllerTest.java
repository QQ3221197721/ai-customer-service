package com.ecommerce.aics.controller;

import com.ecommerce.aics.dto.CustomerMessageRequest;
import com.ecommerce.aics.dto.CustomerMessageResponse;
import com.ecommerce.aics.service.ABTestService;
import com.ecommerce.aics.service.CustomerServiceAgent;
import com.ecommerce.aics.service.MetricsReportService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * CustomerServiceController 集成测试
 */
@WebMvcTest(CustomerServiceController.class)
@DisplayName("CustomerServiceController 集成测试")
class CustomerServiceControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private CustomerServiceAgent customerServiceAgent;

    @MockBean
    private ABTestService abTestService;

    @MockBean
    private MetricsReportService metricsReportService;

    @Nested
    @DisplayName("POST /api/v1/chat 聊天接口测试")
    class ChatEndpointTests {

        @Test
        @DisplayName("有效请求应返回AI响应")
        void shouldReturnAIResponseForValidRequest() throws Exception {
            // Given
            CustomerMessageRequest request = CustomerMessageRequest.builder()
                    .userId("user123")
                    .sessionId("session456")
                    .message("我的订单什么时候发货？")
                    .channel("app")
                    .build();

            CustomerMessageResponse mockResponse = CustomerMessageResponse.builder()
                    .sessionId("session456")
                    .reply("您好，您的订单预计明天发货，请耐心等待。")
                    .intent(CustomerMessageResponse.IntentResult.builder()
                            .category("order")
                            .subCategory("delivery")
                            .score(0.95)
                            .build())
                    .needEscalation(false)
                    .confidence(0.95)
                    .responseTimeMs(150L)
                    .modelVersion("v1.0.0")
                    .abTestGroup("baseline")
                    .build();

            given(customerServiceAgent.processMessage(any())).willReturn(mockResponse);

            // When & Then
            mockMvc.perform(post("/api/v1/chat")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.sessionId").value("session456"))
                    .andExpect(jsonPath("$.reply").exists())
                    .andExpect(jsonPath("$.intent.category").value("order"))
                    .andExpect(jsonPath("$.needEscalation").value(false))
                    .andExpect(jsonPath("$.confidence").value(0.95))
                    .andExpect(jsonPath("$.modelVersion").value("v1.0.0"));
        }

        @Test
        @DisplayName("缺少必填字段应返回400错误")
        void shouldReturn400ForMissingRequiredFields() throws Exception {
            CustomerMessageRequest request = CustomerMessageRequest.builder()
                    .userId("user123")
                    // missing sessionId and message
                    .build();

            mockMvc.perform(post("/api/v1/chat")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("消息超长应返回400错误")
        void shouldReturn400ForTooLongMessage() throws Exception {
            String longMessage = "a".repeat(2001);
            
            CustomerMessageRequest request = CustomerMessageRequest.builder()
                    .userId("user123")
                    .sessionId("session456")
                    .message(longMessage)
                    .build();

            mockMvc.perform(post("/api/v1/chat")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isBadRequest());
        }
    }

    @Nested
    @DisplayName("GET /api/v1/health 健康检查测试")
    class HealthEndpointTests {

        @Test
        @DisplayName("健康检查应返回UP状态")
        void shouldReturnUpStatus() throws Exception {
            mockMvc.perform(get("/api/v1/health"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("UP"))
                    .andExpect(jsonPath("$.service").value("ai-customer-service"))
                    .andExpect(jsonPath("$.timestamp").exists());
        }
    }

    @Nested
    @DisplayName("GET /api/v1/stats 统计接口测试")
    class StatsEndpointTests {

        @Test
        @DisplayName("应返回统计数据")
        void shouldReturnStats() throws Exception {
            given(metricsReportService.getStatsSummary()).willReturn(Map.of(
                    "totalRequests", 10000,
                    "resolutionRate", 0.72,
                    "avgResponseTimeMs", 180
            ));

            mockMvc.perform(get("/api/v1/stats"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalRequests").value(10000))
                    .andExpect(jsonPath("$.resolutionRate").value(0.72));
        }
    }

    @Nested
    @DisplayName("GET /api/v1/ab-test 接口测试")
    class ABTestEndpointTests {

        @Test
        @DisplayName("应返回A/B测试配置")
        void shouldReturnABTestConfig() throws Exception {
            given(abTestService.getConfigSummary()).willReturn(
                    "A/B测试状态: 启用, 基线版本: v1.0.0 (70%), 挑战者版本: v1.1.0 (30%)");

            mockMvc.perform(get("/api/v1/ab-test/config"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.summary").exists())
                    .andExpect(jsonPath("$.status").value("active"));
        }

        @Test
        @DisplayName("应返回用户分流结果")
        void shouldReturnRoutingResult() throws Exception {
            ABTestService.ABTestResult mockResult = new ABTestService.ABTestResult(
                    "v1.1.0", "ai-cs-model-challenger", "challenger", false, false);
            given(abTestService.routeRequest("test-user")).willReturn(mockResult);

            mockMvc.perform(get("/api/v1/ab-test/route/test-user"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.group").value("challenger"))
                    .andExpect(jsonPath("$.modelVersion").value("v1.1.0"));
        }
    }
}
