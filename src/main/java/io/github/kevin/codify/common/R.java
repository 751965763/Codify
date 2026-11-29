package io.github.kevin.codify.common;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.slf4j.MDC;

/**
 * 统一响应体。
 *
 * <p>结构：{@code {code:int, data:T, message:String, traceId:String}}。成功时 code=0。
 *
 * <p>traceId 取 MDC（由 TraceIdFilter 注入，兼容网关透传的 X-Request-Id），
 * 非 HTTP 线程（如启动器）为 null，序列化时跳过。
 *
 * @param <T> 业务数据类型
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class R<T> {

    private int code;
    private T data;
    private String message;
    private String traceId;

    public R() {
    }

    public static <T> R<T> ok(T data) {
        R<T> r = new R<>();
        r.code = ApiCode.SUCCESS;
        r.data = data;
        r.message = "ok";
        r.traceId = MDC.get("traceId");
        return r;
    }

    public static <T> R<T> ok() {
        return ok(null);
    }

    public static <T> R<T> fail(int code, String message) {
        R<T> r = new R<>();
        r.code = code;
        r.message = message;
        r.traceId = MDC.get("traceId");
        return r;
    }

    public int getCode() {
        return code;
    }

    public void setCode(int code) {
        this.code = code;
    }

    public T getData() {
        return data;
    }

    public void setData(T data) {
        this.data = data;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public String getTraceId() {
        return traceId;
    }

    public void setTraceId(String traceId) {
        this.traceId = traceId;
    }
}
