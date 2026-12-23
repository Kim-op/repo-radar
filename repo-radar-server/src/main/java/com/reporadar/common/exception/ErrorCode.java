package com.reporadar.common.exception;

import lombok.Getter;

/**
 * 统一错误码。分段：1xxx 通用，2xxx 参数，3xxx 业务，4xxx 外部依赖。
 */
@Getter
public enum ErrorCode {

    PARAM_ERROR(2001, "参数错误"),
    NOT_FOUND(3001, "数据不存在"),
    STATE_NOT_ALLOWED(3002, "当前状态不允许该操作"),
    EXTERNAL_RATE_LIMITED(4001, "外部接口限流，请稍后重试"),
    EXTERNAL_CALL_FAILED(4002, "外部接口调用失败"),
    LLM_CALL_FAILED(4003, "模型调用失败"),
    SYSTEM_ERROR(1001, "系统内部错误");

    private final int code;
    private final String message;

    ErrorCode(int code, String message) {
        this.code = code;
        this.message = message;
    }
}
