package io.github.kevin.shellforge.codegen.exception;

/**
 * 代码生成期异常（复合主键 / 无主键 / 写盘失败 / 模板渲染失败）。
 *
 * <p>继承 {@link RuntimeException}，由控制器统一兜底（或经全局异常处理返回失败响应）。
 */
public class CodegenException extends RuntimeException {

    public CodegenException(String message) {
        super(message);
    }
}
