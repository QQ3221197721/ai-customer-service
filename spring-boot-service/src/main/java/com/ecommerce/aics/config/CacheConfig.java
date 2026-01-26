package com.ecommerce.aics.config;

import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

import java.util.concurrent.TimeUnit;

/**
 * 缓存配置
 * 
 * 缓存策略：
 * - 用户会话缓存：TTL 30分钟，最大1万条
 * - 模型端点缓存：TTL 5分钟，最大100条
 * - 配置缓存：TTL 1分钟，最大50条
 */
@Configuration
@EnableCaching
public class CacheConfig {

    public static final String USER_SESSION_CACHE = "userSessionCache";
    public static final String MODEL_ENDPOINT_CACHE = "modelEndpointCache";
    public static final String CONFIG_CACHE = "configCache";

    @Bean
    @Primary
    public CacheManager cacheManager() {
        CaffeineCacheManager cacheManager = new CaffeineCacheManager();
        cacheManager.setCaffeine(defaultCaffeineBuilder());
        cacheManager.setCacheNames(java.util.List.of(
                USER_SESSION_CACHE, MODEL_ENDPOINT_CACHE, CONFIG_CACHE
        ));
        return cacheManager;
    }

    @Bean
    public CacheManager userSessionCacheManager() {
        CaffeineCacheManager cacheManager = new CaffeineCacheManager(USER_SESSION_CACHE);
        cacheManager.setCaffeine(Caffeine.newBuilder()
                .maximumSize(10_000)
                .expireAfterWrite(30, TimeUnit.MINUTES)
                .recordStats());
        return cacheManager;
    }

    @Bean
    public CacheManager modelEndpointCacheManager() {
        CaffeineCacheManager cacheManager = new CaffeineCacheManager(MODEL_ENDPOINT_CACHE);
        cacheManager.setCaffeine(Caffeine.newBuilder()
                .maximumSize(100)
                .expireAfterWrite(5, TimeUnit.MINUTES)
                .recordStats());
        return cacheManager;
    }

    private Caffeine<Object, Object> defaultCaffeineBuilder() {
        return Caffeine.newBuilder()
                .maximumSize(1000)
                .expireAfterWrite(10, TimeUnit.MINUTES)
                .recordStats();
    }
}
