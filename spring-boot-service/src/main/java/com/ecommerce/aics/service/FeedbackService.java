package com.ecommerce.aics.service;

import com.ecommerce.aics.dto.FeedbackRequest;
import com.ecommerce.aics.dto.FeedbackResponse;
import com.ecommerce.aics.entity.FeedbackRecord;
import com.ecommerce.aics.repository.FeedbackRepository;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

/**
 * 用户反馈服务
 * 
 * 职责：
 * 1. 收集用户对AI回复的反馈
 * 2. 反馈数据用于模型持续优化
 * 3. 支持反馈统计分析
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FeedbackService {

    private final FeedbackRepository feedbackRepository;
    private final MeterRegistry meterRegistry;

    /**
     * 提交用户反馈
     */
    public FeedbackResponse submitFeedback(FeedbackRequest request) {
        FeedbackRecord record = FeedbackRecord.builder()
                .sessionId(request.getSessionId())
                .userId(request.getUserId())
                .messageIndex(request.getMessageIndex())
                .feedbackType(request.getFeedbackType())
                .rating(request.getRating())
                .comment(request.getComment())
                .originalQuestion(request.getOriginalQuestion())
                .aiResponse(request.getAiResponse())
                .expectedResponse(request.getExpectedResponse())
                .modelVersion(request.getModelVersion())
                .abTestGroup(request.getAbTestGroup())
                .intentCategory(request.getIntentCategory())
                .build();

        FeedbackRecord saved = feedbackRepository.save(record);
        
        // 记录反馈指标
        recordFeedbackMetrics(saved);
        
        log.info("收到用户反馈: sessionId={}, type={}, rating={}", 
                request.getSessionId(), request.getFeedbackType(), request.getRating());

        return FeedbackResponse.builder()
                .feedbackId(saved.getFeedbackId())
                .sessionId(saved.getSessionId())
                .status("received")
                .message("感谢您的反馈，我们会不断改进服务")
                .build();
    }

    /**
     * 异步处理反馈数据（用于模型训练）
     */
    @Async
    public CompletableFuture<Void> processFeedbackForTraining(String sessionId, String feedbackId) {
        return CompletableFuture.runAsync(() -> {
            feedbackRepository.findBySessionIdAndFeedbackId(sessionId, feedbackId)
                    .ifPresent(feedback -> {
                        // 负面反馈需要标注
                        if (feedback.isNegativeFeedback()) {
                            log.info("负面反馈需要人工审核: feedbackId={}", feedbackId);
                            // 可以发送通知到标注系统
                        }
                    });
        });
    }

    /**
     * 查询会话的所有反馈
     */
    public List<FeedbackResponse> getSessionFeedback(String sessionId) {
        return feedbackRepository.findBySessionId(sessionId).stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    /**
     * 获取反馈统计
     */
    public Map<String, Object> getFeedbackStats() {
        List<FeedbackRecord> pendingFeedback = feedbackRepository.findPendingFeedback(1000);
        List<FeedbackRecord> negativeFeedback = feedbackRepository.findNegativeFeedback(1000);
        
        long totalPending = pendingFeedback.size();
        long totalNegative = negativeFeedback.size();
        double avgRating = pendingFeedback.stream()
                .mapToInt(FeedbackRecord::getRating)
                .average()
                .orElse(0.0);

        return Map.of(
                "totalPending", totalPending,
                "totalNegative", totalNegative,
                "averageRating", String.format("%.2f", avgRating),
                "timestamp", Instant.now().toString()
        );
    }

    /**
     * 更新反馈审核状态
     */
    public FeedbackResponse updateFeedbackStatus(String sessionId, String feedbackId, 
                                                  String status, String reviewer) {
        FeedbackRecord updated = feedbackRepository.updateStatus(sessionId, feedbackId, status, reviewer);
        log.info("更新反馈状态: feedbackId={}, status={}, reviewer={}", feedbackId, status, reviewer);
        return toResponse(updated);
    }

    private void recordFeedbackMetrics(FeedbackRecord feedback) {
        // 按反馈类型计数
        Counter.builder("ai_cs_feedback_total")
                .tag("type", feedback.getFeedbackType())
                .tag("model_version", feedback.getModelVersion() != null ? feedback.getModelVersion() : "unknown")
                .tag("group", feedback.getAbTestGroup() != null ? feedback.getAbTestGroup() : "unknown")
                .register(meterRegistry)
                .increment();

        // 按评分计数
        Counter.builder("ai_cs_feedback_rating")
                .tag("rating", String.valueOf(feedback.getRating()))
                .register(meterRegistry)
                .increment();

        // 正面/负面反馈计数
        if (feedback.isPositiveFeedback()) {
            Counter.builder("ai_cs_feedback_positive").register(meterRegistry).increment();
        } else if (feedback.isNegativeFeedback()) {
            Counter.builder("ai_cs_feedback_negative").register(meterRegistry).increment();
        }
    }

    private FeedbackResponse toResponse(FeedbackRecord record) {
        return FeedbackResponse.builder()
                .feedbackId(record.getFeedbackId())
                .sessionId(record.getSessionId())
                .feedbackType(record.getFeedbackType())
                .rating(record.getRating())
                .status(record.getLabelStatus())
                .createdAt(record.getCreatedAt())
                .build();
    }
}
