package com.reporadar.modules.collect.entity;

import com.mybatisflex.annotation.Id;
import com.mybatisflex.annotation.KeyType;
import com.mybatisflex.annotation.Table;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 生成与采集任务（rr_generation_task）。
 * <p>
 * 每一个耗时动作都先落一条任务记录再执行，好处是：
 * 1）进程挂了能看出卡在哪一步；2）失败可查错误信息；3）后续接 XXL-JOB 有状态可依赖。
 */
@Data
@Table("rr_generation_task")
public class RrGenerationTask {

    @Id(keyType = KeyType.Auto)
    private Long id;

    /** FETCH_CANDIDATE / CALC_SCORE / FETCH_DETAIL / GENERATE_ARTICLE / GENERATE_CASE / CRITIC */
    private String taskType;

    /** DAILY_ISSUE / REPO / ISSUE_CASE */
    private String bizType;

    private Long bizId;

    /** INIT / RUNNING / SUCCESS / FAILED / CANCELED */
    private String taskStatus;

    private Integer priority;

    private Integer retryCount;

    private Integer maxRetry;

    private String errorMessage;

    private LocalDateTime startTime;

    private LocalDateTime finishTime;

    /** 链路 ID，和日志一起打，能把一次采集的所有日志串起来 */
    private String traceId;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}