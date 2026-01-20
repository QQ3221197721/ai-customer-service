package com.ecommerce.aics.controller;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.ListTablesResponse;
import software.amazon.awssdk.services.sagemakerruntime.SageMakerRuntimeClient;

import java.util.Map;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * HealthController 单元测试
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("健康检查控制器测试")
class HealthControllerTest {

    @Mock
    private DynamoDbClient dynamoDbClient;

    @Mock
    private SageMakerRuntimeClient sageMakerClient;

    private MeterRegistry meterRegistry;
    private HealthController healthController;

    @BeforeEach
    void setUp() {
        meterRegistry = new SimpleMeterRegistry();
        healthController = new HealthController(dynamoDbClient, sageMakerClient, meterRegistry);
    }

    @Nested
    @DisplayName("存活探针测试")
    class LivenessTests {

        @Test
        @DisplayName("存活探针始终返回UP")
        void livenessShouldAlwaysReturnUp() {
            // When
            ResponseEntity<Map<String, Object>> response = healthController.liveness();

            // Then
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(response.getBody()).containsEntry("status", "UP");
            assertThat(response.getBody()).containsKey("timestamp");
        }
    }

    @Nested
    @DisplayName("就绪探针测试")
    class ReadinessTests {

        @Test
        @DisplayName("所有依赖健康时返回200")
        void shouldReturn200WhenAllDependenciesHealthy() {
            // Given
            when(dynamoDbClient.listTables(any(Consumer.class)))
                    .thenReturn(ListTablesResponse.builder().build());

            // When
            ResponseEntity<Map<String, Object>> response = healthController.readiness();

            // Then
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(response.getBody().get("status")).isEqualTo("UP");
        }

        @Test
        @DisplayName("DynamoDB故障时返回503")
        void shouldReturn503WhenDynamoDBFails() {
            // Given
            when(dynamoDbClient.listTables(any(Consumer.class)))
                    .thenThrow(new RuntimeException("DynamoDB connection failed"));

            // When
            ResponseEntity<Map<String, Object>> response = healthController.readiness();

            // Then
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
            assertThat(response.getBody().get("status")).isEqualTo("DOWN");
        }
    }

    @Nested
    @DisplayName("状态详情测试")
    class StatusTests {

        @Test
        @DisplayName("状态接口返回完整信息")
        void shouldReturnCompleteStatus() {
            // Given
            when(dynamoDbClient.listTables(any(Consumer.class)))
                    .thenReturn(ListTablesResponse.builder().build());

            // When
            ResponseEntity<Map<String, Object>> response = healthController.status();

            // Then
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(response.getBody()).containsKey("service");
            assertThat(response.getBody()).containsKey("version");
            assertThat(response.getBody()).containsKey("timestamp");
            assertThat(response.getBody()).containsKey("health");
            assertThat(response.getBody()).containsKey("metrics");
        }

        @Test
        @DisplayName("状态接口包含正确的服务名")
        void shouldContainCorrectServiceName() {
            // Given
            when(dynamoDbClient.listTables(any(Consumer.class)))
                    .thenReturn(ListTablesResponse.builder().build());

            // When
            ResponseEntity<Map<String, Object>> response = healthController.status();

            // Then
            assertThat(response.getBody().get("service")).isEqualTo("ai-customer-service");
        }
    }

    @Nested
    @DisplayName("Health Indicator 测试")
    class HealthIndicatorTests {

        @Test
        @DisplayName("所有检查通过时返回UP")
        void healthShouldReturnUpWhenAllChecksPass() {
            // Given
            when(dynamoDbClient.listTables(any(Consumer.class)))
                    .thenReturn(ListTablesResponse.builder().build());

            // When
            var health = healthController.health();

            // Then
            assertThat(health.getStatus().getCode()).isEqualTo("UP");
            assertThat(health.getDetails()).containsKey("dynamodb");
            assertThat(health.getDetails()).containsKey("sagemaker");
        }

        @Test
        @DisplayName("DynamoDB检查失败时返回DOWN")
        void healthShouldReturnDownWhenDynamoDBFails() {
            // Given
            when(dynamoDbClient.listTables(any(Consumer.class)))
                    .thenThrow(new RuntimeException("Connection timeout"));

            // When
            var health = healthController.health();

            // Then
            assertThat(health.getStatus().getCode()).isEqualTo("DOWN");
            String dynamoStatus = (String) health.getDetails().get("dynamodb");
            assertThat(dynamoStatus).contains("DOWN");
        }
    }
}
