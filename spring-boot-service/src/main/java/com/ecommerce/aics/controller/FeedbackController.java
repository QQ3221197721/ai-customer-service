package com.ecommerce.aics.controller;

import com.ecommerce.aics.dto.FeedbackRequest;
import com.ecommerce.aics.dto.FeedbackResponse;
import com.ecommerce.aics.service.FeedbackService;
import com.ecommerce.aics.service.MetricsReportService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * 用户反馈控制器
 * 收集用户对AI回答的反馈，用于模型优化
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/feedback")
@RequiredArgsConstructor
public class FeedbackController {

    private final FeedbackService feedbackService;
    private final MetricsReportService metricsReportService;

    /**
     * 提交用户反馈
     * 
     * @param request 反馈请求
     * @return 反馈响应
     */
    @PostMapping
    public ResponseEntity<FeedbackResponse> submitFeedback(
            @Valid @RequestBody FeedbackRequest request) {
        
        log.info("收到用户反馈: sessionId={}, rating={}", 
                request.getSessionId(), request.getRating());
        
        FeedbackResponse response = feedbackService.submitFeedback(request);
        
        // 异步处理反馈用于训练
        feedbackService.processFeedbackForTraining(
                request.getSessionId(),
                request.getMessageId(),
                request.getRating()
        );
        
        return ResponseEntity.ok(response);
    }

    /**
     * 获取会话反馈历史
     */
    @GetMapping("/session/{sessionId}")
    public ResponseEntity<Map<String, Object>> getSessionFeedback(
            @PathVariable String sessionId) {
        
        return ResponseEntity.ok(Map.of(
                "sessionId", sessionId,
                "feedbacks", feedbackService.getSessionFeedbacks(sessionId)
        ));
    }

    /**
     * 获取反馈统计
     */
    @GetMapping("/stats")
    public ResponseEntity<Map<String, Object>> getFeedbackStats() {
        return ResponseEntity.ok(metricsReportService.getStatsSummary());
    }

    /**
     * 批量提交反馈 (用于离线同步)
     */
    @PostMapping("/batch")
    public ResponseEntity<Map<String, Object>> batchSubmitFeedback(
            @Valid @RequestBody java.util.List<FeedbackRequest> requests) {
        
        log.info("批量提交反馈: count={}", requests.size());
        
        int successCount = 0;
        int failCount = 0;
        
        for (FeedbackRequest request : requests) {
            try {
                feedbackService.submitFeedback(request);
                successCount++;
            } catch (Exception e) {
                log.warn("反馈提交失败: sessionId={}, error={}", 
                        request.getSessionId(), e.getMessage());
                failCount++;
            }
        }
        
        return ResponseEntity.ok(Map.of(
                "total", requests.size(),
                "success", successCount,
                "failed", failCount
        ));
    }
}
