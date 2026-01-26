package com.ecommerce.aics.config;

import com.ecommerce.aics.entity.Conversation;
import com.ecommerce.aics.entity.FeedbackRecord;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedClient;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;

/**
 * DynamoDB Enhanced Client 配置
 * 提供类型安全的 DynamoDB 操作
 */
@Configuration
public class DynamoDBConfig {

    private final DynamoDbClient dynamoDbClient;

    public DynamoDBConfig(DynamoDbClient dynamoDbClient) {
        this.dynamoDbClient = dynamoDbClient;
    }

    @Bean
    public DynamoDbEnhancedClient dynamoDbEnhancedClient() {
        return DynamoDbEnhancedClient.builder()
                .dynamoDbClient(dynamoDbClient)
                .build();
    }

    @Bean
    public DynamoDbTable<Conversation> conversationTable(DynamoDbEnhancedClient enhancedClient) {
        return enhancedClient.table("ai_cs_conversations", 
                TableSchema.fromBean(Conversation.class));
    }

    @Bean
    public DynamoDbTable<FeedbackRecord> feedbackTable(DynamoDbEnhancedClient enhancedClient) {
        return enhancedClient.table("ai_cs_feedbacks", 
                TableSchema.fromBean(FeedbackRecord.class));
    }
}
