package io.github.kevin.codify.common.annotation;

import io.github.kevin.codify.common.enums.OperTypeEnum;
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

    /**
     * 业务执行前的状态快照 SpEL，仅解析代码内配置的注解表达式。
     *
     * <p>支持 {@code #p0}、{@code #p1} 等方法参数以及 {@code #request}；
     * 可通过 {@code @beanName} 调用 Spring Bean。为空时不采集前置状态。
     * 表达式求值结果会经过敏感字段脱敏、JSON 序列化和长度截断。
     */
    String beforeState() default "";

    /**
     * 业务执行后的状态快照 SpEL，仅解析代码内配置的注解表达式。
     *
     * <p>除前置状态支持的变量外，还可使用 {@code #result} 获取业务返回值。
     * 为空时不采集后置状态；采集失败不会影响业务结果。
     */
    String afterState() default "";
}
