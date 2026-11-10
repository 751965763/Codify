package io.github.kevin.shellforge.common;

/**
 * 业务异常，携带响应码，由 {@link GlobalExceptionHandler} 统一转换为 {@link R}。
 */
public class BusinessException extends RuntimeException {

    private final int code;

    public BusinessException(int code, String message) {
        super(message);
        this.code = code;
    }

    public int getCode() {
        return code;
    }
}
