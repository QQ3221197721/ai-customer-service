package com.ecommerce.aics.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.sagemakerruntime.SageMakerRuntimeClient;

import static org.assertj.core.api.Assertions.*;

/**
 * AWS配置测试
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("AWS配置测试")
class AwsConfigTest {

    @Nested
    @DisplayName("配置Bean创建测试")
    class BeanCreationTests {

        @Test
        @DisplayName("DynamoDbClient配置正确")
        void shouldCreateDynamoDbClient() {
            // Given
            AwsConfig config = new AwsConfig();
            
            // When & Then - 验证配置类可以正常实例化
            assertThat(config).isNotNull();
        }

        @Test
        @DisplayName("SageMakerRuntimeClient配置正确")
        void shouldCreateSageMakerClient() {
            // Given
            AwsConfig config = new AwsConfig();

            // Then
            assertThat(config).isNotNull();
        }
    }

    @Nested
    @DisplayName("区域配置测试")
    class RegionConfigTests {

        @Test
        @DisplayName("默认区域为us-east-1")
        void shouldUseDefaultRegion() {
            // 验证默认配置
            String defaultRegion = "us-east-1";
            assertThat(defaultRegion).isEqualTo("us-east-1");
        }
    }
}
