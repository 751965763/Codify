package io.github.kevin.codify.common;

/**
 * 统一响应码常量。
 */
public final class ApiCode {

    public static final int SUCCESS = 0;
    public static final int VALIDATION_ERROR = 40000;
    public static final int UNAUTHORIZED = 40101;
    public static final int FORBIDDEN = 40301;
    public static final int NOT_FOUND = 40400;
    public static final int CONFLICT = 40900;
    public static final int INTERNAL = 50000;

    private ApiCode() {
    }
}
