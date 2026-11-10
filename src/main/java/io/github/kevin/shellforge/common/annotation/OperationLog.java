package io.github.kevin.shellforge.common.annotation;

import io.github.kevin.shellforge.common.enums.OperTypeEnum;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 操作日志注解，标注在 Controller 方法上自动记录操作日志。
 *
 * <p>AOP 切面 {@code OperationLogAspect} 拦截带本注解的方法，
 * 提取用户/IP/路径/入参/耗时/响应状态等信息，异步写入 {@code sys_operation_log} 表。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface OperationLog {

    /**
     * 操作描述（人类可读，如"新增用户"）。
     * 为空时 AOP 使用 Controller 方法名作��默认描述。
     */
    String value() default "";

    /**
     * 操作类型，默认 {@link OperTypeEnum#OTHER}。
     * 新增/修改/删除操作必须指定正确的枚举值。
     */
    OperTypeEnum type() default OperTypeEnum.OTHER;

    /**
     * 中文菜单名称（如"用户管理"、"主机管理"）。
     * 非空时优先存储到操作日志的 {@code operPath} 字段，替代英文请求路径。
     *
     * @since V8
     */
    String menuName() default "";
}
