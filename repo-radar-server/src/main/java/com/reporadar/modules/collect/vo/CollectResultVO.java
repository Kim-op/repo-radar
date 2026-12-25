package com.reporadar.modules.collect.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;

/**
 * 一次采集的执行结果。
 * <p>
 * 把新增/更新/跳过分别计数，是为了验证"重复触发是幂等的"：
 * 第二次跑，snapshotCreated 和 candidateCreated 应该都是 0。
 */
@Data
@Schema(description = "采集执行结果")
public class CollectResultVO {

    @Schema(description = "采集日期")
    private LocalDate date;

    @Schema(description = "去重后、截断前的候选命中数")
    private Integer fetchedCount;

    @Schema(description = "实际处理的候选数")
    private Integer handledCount;

    @Schema(description = "新建仓库数")
    private Integer repoCreated;

    @Schema(description = "更新已有仓库数")
    private Integer repoUpdated;

    @Schema(description = "新建快照数")
    private Integer snapshotCreated;

    @Schema(description = "已存在而跳过的快照数")
    private Integer snapshotSkipped;

    @Schema(description = "新建候选记录数")
    private Integer candidateCreated;

    @Schema(description = "任务 ID")
    private Long taskId;

    @Schema(description = "链路 ID")
    private String traceId;

    @Schema(description = "耗时毫秒")
    private Long costMs;
}