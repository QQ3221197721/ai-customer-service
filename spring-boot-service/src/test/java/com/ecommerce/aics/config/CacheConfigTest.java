package com.ecommerce.aics.config;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cache.CacheManager;

import static org.assertj.core.api.Assertions.*;

/**
 * CacheConfig 单元测试
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("缓存配置测试")
class CacheConfigTest {

    private CacheConfig cacheConfig;

    @BeforeEach
    void setUp() {
        cacheConfig = new CacheConfig();
    }

    @Nested
    @DisplayName("缓存管理器测试")
    class CacheManagerTests {

        @Test
        @DisplayName("默认缓存管理器创建成功")
        void shouldCreateDefaultCacheManager() {
            CacheManager cacheManager = cacheConfig.cacheManager();

            assertThat(cacheManager).isNotNull();
            assertThat(cacheManager.getCacheNames()).containsExactlyInAnyOrder(
                    CacheConfig.USER_SESSION_CACHE,
                    CacheConfig.MODEL_ENDPOINT_CACHE,
                    CacheConfig.CONFIG_CACHE
            );
        }

        @Test
        @DisplayName("用户会话缓存管理器创建成功")
        void shouldCreateUserSessionCacheManager() {
            CacheManager cacheManager = cacheConfig.userSessionCacheManager();

            assertThat(cacheManager).isNotNull();
            assertThat(cacheManager.getCacheNames()).contains(CacheConfig.USER_SESSION_CACHE);
        }

        @Test
        @DisplayName("模型端点缓存管理器创建成功")
        void shouldCreateModelEndpointCacheManager() {
            CacheManager cacheManager = cacheConfig.modelEndpointCacheManager();

            assertThat(cacheManager).isNotNull();
            assertThat(cacheManager.getCacheNames()).contains(CacheConfig.MODEL_ENDPOINT_CACHE);
        }
    }

    @Nested
    @DisplayName("缓存常量测试")
    class CacheConstantsTests {

        @Test
        @DisplayName("缓存名称定义正确")
        void shouldHaveCorrectCacheNames() {
            assertThat(CacheConfig.USER_SESSION_CACHE).isEqualTo("userSessionCache");
            assertThat(CacheConfig.MODEL_ENDPOINT_CACHE).isEqualTo("modelEndpointCache");
            assertThat(CacheConfig.CONFIG_CACHE).isEqualTo("configCache");
        }
    }
}
