package com.reporadar.common.api;

import lombok.Data;

/**
 * 统一接口返回结构。前端只认 code：0 成功，非 0 失败。
 */
@Data
public class Result<T> {

    public static final int SUCCESS = 0;

    private int code;
    private String message;
    private T data;

    public static <T> Result<T> ok(T data) {
        Result<T> r = new Result<>();
        r.setCode(SUCCESS);
        r.setMessage("ok");
        r.setData(data);
        return r;
    }

    public static <T> Result<T> ok() {
        return ok(null);
    }

    public static <T> Result<T> fail(int code, String message) {
        Result<T> r = new Result<>();
        r.setCode(code);
        r.setMessage(message);
        return r;
    }
}
