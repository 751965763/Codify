package io.github.kevin.shellforge.common;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * 统一响应体。
 *
 * <p>结构：{@code {code:int, data:T, message:String}}。成功时 code=0。
 *
 * @param <T> 业务数据类型
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class R<T> {

    private int code;
    private T data;
    private String message;

    public R() {
    }

    public static <T> R<T> ok(T data) {
        R<T> r = new R<>();
        r.code = ApiCode.SUCCESS;
        r.data = data;
        r.message = "ok";
        return r;
    }

    public static <T> R<T> ok() {
        return ok(null);
    }

    public static <T> R<T> fail(int code, String message) {
        R<T> r = new R<>();
        r.code = code;
        r.message = message;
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
}
