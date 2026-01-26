package com.ecommerce.aics.exception;

import com.ecommerce.aics.dto.CustomerMessageRequest;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;

import java.util.List;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * GlobalExceptionHandler 单元测试
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("全局异常处理器测试")
class GlobalExceptionHandlerTest {

    private GlobalExceptionHandler exceptionHandler;

    @BeforeEach
    void setUp() {
        exceptionHandler = new GlobalExceptionHandler();
    }

    @Nested
    @DisplayName("业务异常处理测试")
    class BusinessExceptionTests {

        @Test
        @DisplayName("处理业务异常返回400")
        void shouldHandleBusinessException() {
            // Given
            BusinessException exception = new BusinessException("订单不存在", "ORDER_NOT_FOUND");

            // When
            ResponseEntity<ErrorResponse> response = exceptionHandler.handleBusinessException(exception);

            // Then
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(response.getBody().getCode()).isEqualTo("ORDER_NOT_FOUND");
            assertThat(response.getBody().getMessage()).isEqualTo("订单不存在");
        }

        @Test
        @DisplayName("业务异常包含时间戳")
        void shouldIncludeTimestamp() {
            // Given
            BusinessException exception = new BusinessException("参数错误", "INVALID_PARAM");

            // When
            ResponseEntity<ErrorResponse> response = exceptionHandler.handleBusinessException(exception);

            // Then
            assertThat(response.getBody().getTimestamp()).isNotNull();
        }
    }

    @Nested
    @DisplayName("限流异常处理测试")
    class RateLimitExceptionTests {

        @Test
        @DisplayName("限流异常返回429")
        void shouldHandleRateLimitException() {
            // Given
            RateLimitExceededException exception = new RateLimitExceededException("请求过于频繁，请稍后重试");

            // When
            ResponseEntity<ErrorResponse> response = exceptionHandler.handleRateLimitException(exception);

            // Then
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
            assertThat(response.getBody().getCode()).isEqualTo("RATE_LIMIT_EXCEEDED");
        }

        @Test
        @DisplayName("限流异常包含Retry-After头")
        void shouldIncludeRetryAfterHeader() {
            // Given
            RateLimitExceededException exception = new RateLimitExceededException("请求过于频繁");

            // When
            ResponseEntity<ErrorResponse> response = exceptionHandler.handleRateLimitException(exception);

            // Then
            assertThat(response.getHeaders().containsKey("Retry-After")).isTrue();
        }
    }

    @Nested
    @DisplayName("参数校验异常测试")
    class ValidationExceptionTests {

        @Test
        @DisplayName("处理参数校验异常")
        void shouldHandleValidationException() {
            // Given
            BindingResult bindingResult = mock(BindingResult.class);
            FieldError fieldError = new FieldError("request", "sessionId", "不能为空");
            when(bindingResult.getFieldErrors()).thenReturn(List.of(fieldError));

            MethodArgumentNotValidException exception = mock(MethodArgumentNotValidException.class);
            when(exception.getBindingResult()).thenReturn(bindingResult);

            // When
            ResponseEntity<ErrorResponse> response = exceptionHandler.handleValidationException(exception);

            // Then
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(response.getBody().getCode()).isEqualTo("VALIDATION_ERROR");
        }

        @Test
        @DisplayName("校验异常包含字段错误详情")
        void shouldIncludeFieldErrors() {
            // Given
            BindingResult bindingResult = mock(BindingResult.class);
            List<FieldError> fieldErrors = List.of(
                    new FieldError("request", "sessionId", "不能为空"),
                    new FieldError("request", "message", "长度超限")
            );
            when(bindingResult.getFieldErrors()).thenReturn(fieldErrors);

            MethodArgumentNotValidException exception = mock(MethodArgumentNotValidException.class);
            when(exception.getBindingResult()).thenReturn(bindingResult);

            // When
            ResponseEntity<ErrorResponse> response = exceptionHandler.handleValidationException(exception);

            // Then
            assertThat(response.getBody().getDetails()).isNotNull();
        }
    }

    @Nested
    @DisplayName("通用异常处理测试")
    class GenericExceptionTests {

        @Test
        @DisplayName("处理未知异常返回500")
        void shouldHandleGenericException() {
            // Given
            Exception exception = new RuntimeException("系统内部错误");

            // When
            ResponseEntity<ErrorResponse> response = exceptionHandler.handleGenericException(exception);

            // Then
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
            assertThat(response.getBody().getCode()).isEqualTo("INTERNAL_ERROR");
        }

        @Test
        @DisplayName("生产环境隐藏异常详情")
        void shouldHideExceptionDetailsInProduction() {
            // Given
            Exception exception = new RuntimeException("敏感错误信息");

            // When
            ResponseEntity<ErrorResponse> response = exceptionHandler.handleGenericException(exception);

            // Then
            // 生产环境下不应暴露详细堆栈
            assertThat(response.getBody().getMessage()).doesNotContain("敏感");
        }
    }

    @Nested
    @DisplayName("ErrorResponse构建测试")
    class ErrorResponseTests {

        @Test
        @DisplayName("ErrorResponse包含所有必要字段")
        void shouldContainAllRequiredFields() {
            // Given
            ErrorResponse errorResponse = ErrorResponse.builder()
                    .code("TEST_ERROR")
                    .message("测试错误")
                    .path("/api/test")
                    .build();

            // Then
            assertThat(errorResponse.getCode()).isEqualTo("TEST_ERROR");
            assertThat(errorResponse.getMessage()).isEqualTo("测试错误");
            assertThat(errorResponse.getPath()).isEqualTo("/api/test");
            assertThat(errorResponse.getTimestamp()).isNotNull();
        }
    }
}
