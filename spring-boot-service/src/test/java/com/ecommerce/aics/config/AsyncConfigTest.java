package com.ecommerce.aics.config;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.concurrent.Executor;

import static org.assertj.core.api.Assertions.*;

/**
 * AsyncConfig 单元测试
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("异步配置测试")
class AsyncConfigTest {

    private AsyncConfig asyncConfig;
    private MeterRegistry meterRegistry;

    @BeforeEach
    void setUp() {
        meterRegistry = new SimpleMeterRegistry();
        asyncConfig = new AsyncConfig(meterRegistry);
    }

    @Nested
    @DisplayName("线程池创建测试")
    class ExecutorCreationTests {

        @Test
        @DisplayName("默认异步执行器创建成功")
        void shouldCreateDefaultAsyncExecutor() {
            Executor executor = asyncConfig.getAsyncExecutor();

            assertThat(executor).isNotNull();
        }

        @Test
        @DisplayName("IO执行器创建成功")
        void shouldCreateIoExecutor() {
            Executor executor = asyncConfig.ioTaskExecutor();

            assertThat(executor).isNotNull();
        }

        @Test
        @DisplayName("指标执行器创建成功")
        void shouldCreateMetricsExecutor() {
            Executor executor = asyncConfig.metricsTaskExecutor();

            assertThat(executor).isNotNull();
        }
    }

    @Nested
    @DisplayName("异常处理器测试")
    class ExceptionHandlerTests {

        @Test
        @DisplayName("异常处理器不为空")
        void shouldHaveAsyncExceptionHandler() {
            var handler = asyncConfig.getAsyncUncaughtExceptionHandler();

            assertThat(handler).isNotNull();
        }
    }

    @Nested
    @DisplayName("指标注册测试")
    class MetricsTests {

        @Test
        @DisplayName("执行器创建后注册监控指标")
        void shouldRegisterMetricsAfterCreation() {
            asyncConfig.getAsyncExecutor();

            // 验证指标已注册
            assertThat(meterRegistry.find("thread_pool_active_async_executor").gauge()).isNotNull();
            assertThat(meterRegistry.find("thread_pool_size_async_executor").gauge()).isNotNull();
        }
    }
}
