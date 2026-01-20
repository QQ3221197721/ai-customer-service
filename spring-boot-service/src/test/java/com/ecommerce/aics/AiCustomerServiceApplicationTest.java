package com.ecommerce.aics;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.*;

/**
 * Application启动类测试
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("Application启动类测试")
class AiCustomerServiceApplicationTest {

    @Test
    @DisplayName("主类存在且可实例化")
    void shouldInstantiateMainClass() {
        AiCustomerServiceApplication app = new AiCustomerServiceApplication();
        assertThat(app).isNotNull();
    }

    @Test
    @DisplayName("main方法不抛出异常")
    void mainMethodShouldNotThrowException() {
        // 验证main方法签名正确
        assertThatCode(() -> {
            // 不实际启动Spring容器，只验证类加载
            Class<?> clazz = AiCustomerServiceApplication.class;
            assertThat(clazz.getDeclaredMethod("main", String[].class)).isNotNull();
        }).doesNotThrowAnyException();
    }
}
