package com.reporadar.modules.article.entity;

import com.mybatisflex.annotation.Id;
import com.mybatisflex.annotation.KeyType;
import com.mybatisflex.annotation.Table;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 大模型调用日志（rr_llm_call_log）。
 * <p>
 * 贯穿规则"所有外部调用（GitHub、大模型）有超时、重试上限、日志落表"：
 * Writer 和 Critic 的<b>每一次</b>调用（包括打回重写的第二次）都落一行，
 * 成功记 token 用量，失败记 error_message，事后能按 trace_id 串起同一张卡的完整生成过程。
 * <p>
 * 注意 input_text / output_text 是 mediumtext：Prompt 和模型输出都可能很长，
 * 不能只存"调用成功"这一个状态，否则"模型当时到底看到了什么"永远无法复盘。
 */
@Data
@Table("rr_llm_call_log")
public class RrLlmCallLog {

    @Id(keyType = KeyType.Auto)
    private Long id;

    /** 关联任务 ID（rr_generation_task.id），M4 暂不建任务行，留 null */
    private Long taskId;

    /** 一次"生成一张卡"的全链路 ID：Writer 首写、Critic 评审、打回重写共用同一个 trace_id */
    private String traceId;

    /** WRITER / CRITIC */
    private String roleType;

    /** 供应商标识，如 deepseek（按 base-url 主机名推导） */
    private String provider;

    /** 实际调用的模型名（请求里的 model，或响应里回传的 model） */
    private String modelName;

    /** 本次使用的 Prompt 版本，如 WRITER_V1 / CRITIC_V1 */
    private String promptVersion;

    private String inputText;

    private String outputText;

    private Integer promptTokens;

    private Integer completionTokens;

    private Integer totalTokens;

    /** 本次调用耗时（毫秒），从发请求前到拿到响应/异常 */
    private Long latencyMs;

    /** SUCCESS / FAILED */
    private String callStatus;

    /** 失败原因，最长 2000 字符（表字段长度），超长截断 */
    private String errorMessage;

    private LocalDateTime createTime;
}