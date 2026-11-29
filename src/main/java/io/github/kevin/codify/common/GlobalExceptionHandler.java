package io.github.kevin.codify.common;

import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.exception.NotRoleException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 全局异常处理器：将异常统一转换为 {@link R} 响应体。
 */
@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    /** 参数校验失败（@Valid / @AssertTrue 等）。 */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public R<Void> handleValidation(MethodArgumentNotValidException ex) {
        String message = "参数校验失败";
        FieldError fieldError = ex.getBindingResult().getFieldError();
        if (fieldError != null) {
            message = fieldError.getField() + ": " + fieldError.getDefaultMessage();
        }
        return R.fail(ApiCode.VALIDATION_ERROR, message);
    }

    /** 业务异常，使用其携带的响应码。 */
    @ExceptionHandler(BusinessException.class)
    public R<Void> handleBusiness(BusinessException ex) {
        return R.fail(ex.getCode(), ex.getMessage());
    }

    /** 未登录或登录已过期（Sa-Token 拦截器/注解触发）。 */
    @ExceptionHandler(NotLoginException.class)
    public R<Void> handleNotLogin(NotLoginException ex) {
        return R.fail(ApiCode.UNAUTHORIZED, "未登录或登录已过期");
    }

    /** 无权限（@SaCheckPermission / @SaCheckRole 触发）。 */
    @ExceptionHandler({NotPermissionException.class, NotRoleException.class})
    public R<Void> handleForbidden(Exception ex) {
        return R.fail(ApiCode.FORBIDDEN, "无权限");
    }

    /** 其余未预期异常。 */
    @ExceptionHandler(Exception.class)
    public R<Void> handleOther(Exception ex) {
        log.error("处理请求时发生未预期异常", ex);
        return R.fail(ApiCode.INTERNAL, "系统繁忙，请稍后再试");
    }
}
