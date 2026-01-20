package com.ecommerce.aics.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/**
 * 业务异常基类
 */
@Getter
public class BusinessException extends RuntimeException {

    private final String code;
    private final HttpStatus httpStatus;

    public BusinessException(String code, String message) {
        this(code, message, HttpStatus.BAD_REQUEST);
    }

    public BusinessException(String code, String message, HttpStatus httpStatus) {
        super(message);
        this.code = code;
        this.httpStatus = httpStatus;
    }

    public static BusinessException sessionNotFound(String sessionId) {
        return new BusinessException("SESSION_NOT_FOUND", 
                "会话不存在: " + sessionId, HttpStatus.NOT_FOUND);
    }

    public static BusinessException userBlocked(String userId) {
        return new BusinessException("USER_BLOCKED", 
                "用户已被限制使用AI客服", HttpStatus.FORBIDDEN);
    }

    public static BusinessException invalidMessageContent() {
        return new BusinessException("INVALID_MESSAGE", 
                "消息内容包含非法字符或格式不正确");
    }

    public static BusinessException modelVersionNotFound(String version) {
        return new BusinessException("MODEL_VERSION_NOT_FOUND",
                "模型版本不存在: " + version, HttpStatus.NOT_FOUND);
    }
}
