package com.reporadar.modules.pipeline.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * 一次整链运行的结果快照。
 * <p>
 * 状态只有四种，语义要分清楚：
 * SUCCESS 每步都成；PARTIAL 跑完了但有步骤被跳过（比如已经有了卡、或没通过卡所以不发布）；
 * FAILED 某一步抛异常，后面的步骤全部 SKIPPED；BUSY 上一次还没跑完就又被触发。
 * <p>
 * 注意：这个对象只存在内存里（最近一次），进程重启就没了。
 * "今天到底出没出刊"的真值在库里（rr_daily_issue.publish_status），不靠这个快照。
 */
@Data
@Schema(description = "整链运行结果")
public class PipelineRunVO {

    @Schema(description = "运行编号，日期 + 毫秒时间戳", example = "pipe-2026-12-31-1798708527354")
    private String runId;

    @Schema(description = "出刊日期", example = "2026-12-31")
    private LocalDate date;

    @Schema(description = "SUCCESS / PARTIAL / FAILED / BUSY")
    private String status;

    @Schema(description = "开始时间 yyyy-MM-dd HH:mm:ss")
    private String startTime;

    @Schema(description = "结束时间，运行中为空")
    private String endTime;

    @Schema(description = "总耗时（毫秒）")
    private long costMs;

    @Schema(description = "触发方式：MANUAL 手动 / SCHEDULED 定时")
    private String trigger;

    @Schema(description = "当天刊期 id，跑到 M4 才有值")
    private Long dailyIssueId;

    @Schema(description = "M3 入选数")
    private int selectedCount;

    @Schema(description = "M4 通过数")
    private int approvedCount;

    @Schema(description = "刊期最终状态：PUBLISHED / DRAFT / 空（没跑到发布）")
    private String publishStatus;

    @Schema(description = "失败或被跳过时的一句话原因")
    private String message;

    @Schema(description = "逐步结果，按执行顺序")
    private List<PipelineStepVO> steps = new ArrayList<>();
}
