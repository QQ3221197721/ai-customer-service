package com.ecommerce.aics.exception;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import software.amazon.awssdk.services.sagemakerruntime.model.SageMakerRuntimeException;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

/**
 * 全局异常处理器
 * 
 * 统一处理：
 * - 参数校验异常
 * - SageMaker调用异常
 * - 业务异常
 * - 系统异常
 */
@Slf4j
@RestControllerAdvice
@RequiredArgsConstructor
public class GlobalExceptionHandler {

    private final MeterRegistry meterRegistry;

    /**
     * 参数校验异常
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidationException(
            MethodArgumentNotValidException ex,
            HttpServletRequest request) {
        
        Map<String, String> errors = new HashMap<>();
        ex.getBindingResult().getAllErrors().forEach(error -> {
            String fieldName = ((FieldError) error).getField();
            String errorMessage = error.getDefaultMessage();
            errors.put(fieldName, errorMessage);
        });
        
        log.warn("参数校验失败: path={}, errors={}", request.getRequestURI(), errors);
        recordErrorMetric("validation_error");
        
        return ResponseEntity.badRequest().body(ErrorResponse.builder()
                .code("VALIDATION_ERROR")
                .message("参数校验失败")
                .details(errors)
                .path(request.getRequestURI())
                .timestamp(LocalDateTime.now())
                .build());
    }

    /**
     * SageMaker调用异常
     */
    @ExceptionHandler(SageMakerRuntimeException.class)
    public ResponseEntity<ErrorResponse> handleSageMakerException(
            SageMakerRuntimeException ex,
            HttpServletRequest request) {
        
        log.error("SageMaker调用失败: path={}, error={}", request.getRequestURI(), ex.getMessage(), ex);
        recordErrorMetric("sagemaker_error");
        
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(ErrorResponse.builder()
                .code("MODEL_SERVICE_ERROR")
                .message("AI模型服务暂时不可用，请稍后重试")
                .path(request.getRequestURI())
                .timestamp(LocalDateTime.now())
                .build());
    }

    /**
     * 业务异常
     */
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ErrorResponse> handleBusinessException(
            BusinessException ex,
            HttpServletRequest request) {
        
        log.warn("业务异常: path={}, code={}, message={}", 
                request.getRequestURI(), ex.getCode(), ex.getMessage());
        recordErrorMetric("business_error");
        
        return ResponseEntity.status(ex.getHttpStatus()).body(ErrorResponse.builder()
                .code(ex.getCode())
                .message(ex.getMessage())
                .path(request.getRequestURI())
                .timestamp(LocalDateTime.now())
                .build());
    }

    /**
     * 限流异常
     */
    @ExceptionHandler(RateLimitExceededException.class)
    public ResponseEntity<ErrorResponse> handleRateLimitException(
            RateLimitExceededException ex,
            HttpServletRequest request) {
        
        log.warn("触发限流: path={}, userId={}", request.getRequestURI(), ex.getUserId());
        recordErrorMetric("rate_limit");
        
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(ErrorResponse.builder()
                .code("RATE_LIMIT_EXCEEDED")
                .message("请求过于频繁，请稍后重试")
                .path(request.getRequestURI())
                .timestamp(LocalDateTime.now())
                .build());
    }

    /**
     * 未知异常
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleGenericException(
            Exception ex,
            HttpServletRequest request) {
        
        log.error("系统异常: path={}, error={}", request.getRequestURI(), ex.getMessage(), ex);
        recordErrorMetric("system_error");
        
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(ErrorResponse.builder()
                .code("INTERNAL_ERROR")
                .message("系统繁忙，请稍后重试")
                .path(request.getRequestURI())
                .timestamp(LocalDateTime.now())
                .build());
    }

    private void recordErrorMetric(String errorType) {
        Counter.builder("ai_cs_errors_total")
                .tag("type", errorType)
                .register(meterRegistry)
                .increment();
    }
}
