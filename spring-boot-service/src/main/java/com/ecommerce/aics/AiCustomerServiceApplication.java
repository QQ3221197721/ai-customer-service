package com.ecommerce.aics;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * AI客服智能体服务启动类
 * 
 * 核心能力：
 * - 日均处理10万+用户消息
 * - AI直接解决率达70%+
 * - 模型迭代周期≤2天
 * - 故障回滚时间<5分钟
 */
@SpringBootApplication
@EnableAsync
@EnableScheduling
public class AiCustomerServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(AiCustomerServiceApplication.class, args);
    }
}
