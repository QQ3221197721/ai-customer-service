package com.ecommerce.aics.repository;

import com.ecommerce.aics.entity.FeedbackRecord;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Repository;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedClient;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryConditional;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;

import jakarta.annotation.PostConstruct;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 用户反馈数据访问层
 */
@Slf4j
@Repository
@RequiredArgsConstructor
public class FeedbackRepository {

    private static final String TABLE_NAME = "ai-cs-feedback";

    private final DynamoDbClient dynamoDbClient;
    private DynamoDbEnhancedClient enhancedClient;
    private DynamoDbTable<FeedbackRecord> feedbackTable;

    @PostConstruct
    public void init() {
        this.enhancedClient = DynamoDbEnhancedClient.builder()
                .dynamoDbClient(dynamoDbClient)
                .build();
        this.feedbackTable = enhancedClient.table(TABLE_NAME, 
                TableSchema.fromBean(FeedbackRecord.class));
    }

    /**
     * 保存反馈记录
     */
    public FeedbackRecord save(FeedbackRecord feedback) {
        if (feedback.getFeedbackId() == null) {
            feedback.setFeedbackId(UUID.randomUUID().toString());
        }
        if (feedback.getCreatedAt() == null) {
            feedback.setCreatedAt(Instant.now());
        }
        feedback.setUpdatedAt(Instant.now());
        if (feedback.getLabelStatus() == null) {
            feedback.setLabelStatus("pending");
        }
        
        feedbackTable.putItem(feedback);
        log.debug("保存反馈记录: sessionId={}, feedbackId={}, type={}", 
                feedback.getSessionId(), feedback.getFeedbackId(), feedback.getFeedbackType());
        
        return feedback;
    }

    /**
     * 根据会话ID和反馈ID查询
     */
    public Optional<FeedbackRecord> findBySessionIdAndFeedbackId(String sessionId, String feedbackId) {
        Key key = Key.builder()
                .partitionValue(sessionId)
                .sortValue(feedbackId)
                .build();
        return Optional.ofNullable(feedbackTable.getItem(key));
    }

    /**
     * 查询会话的所有反馈
     */
    public List<FeedbackRecord> findBySessionId(String sessionId) {
        QueryConditional queryConditional = QueryConditional.keyEqualTo(
                Key.builder().partitionValue(sessionId).build());
        
        return feedbackTable.query(queryConditional)
                .items()
                .stream()
                .collect(Collectors.toList());
    }

    /**
     * 查询待审核的反馈
     */
    public List<FeedbackRecord> findPendingFeedback(int limit) {
        // 注意：实际应用中应使用GSI进行此类查询
        return feedbackTable.scan()
                .items()
                .stream()
                .filter(f -> "pending".equals(f.getLabelStatus()))
                .limit(limit)
                .collect(Collectors.toList());
    }

    /**
     * 查询负面反馈
     */
    public List<FeedbackRecord> findNegativeFeedback(int limit) {
        return feedbackTable.scan()
                .items()
                .stream()
                .filter(FeedbackRecord::isNegativeFeedback)
                .limit(limit)
                .collect(Collectors.toList());
    }

    /**
     * 更新反馈状态
     */
    public FeedbackRecord updateStatus(String sessionId, String feedbackId, 
                                       String status, String labeledBy) {
        Optional<FeedbackRecord> existing = findBySessionIdAndFeedbackId(sessionId, feedbackId);
        if (existing.isPresent()) {
            FeedbackRecord feedback = existing.get();
            feedback.setLabelStatus(status);
            feedback.setLabeledBy(labeledBy);
            feedback.setUpdatedAt(Instant.now());
            feedbackTable.putItem(feedback);
            return feedback;
        }
        throw new RuntimeException("Feedback not found: " + sessionId + "/" + feedbackId);
    }

    /**
     * 删除反馈记录
     */
    public void delete(String sessionId, String feedbackId) {
        Key key = Key.builder()
                .partitionValue(sessionId)
                .sortValue(feedbackId)
                .build();
        feedbackTable.deleteItem(key);
        log.debug("删除反馈记录: sessionId={}, feedbackId={}", sessionId, feedbackId);
    }
}
