package com.reporadar.modules.pipeline.controller;

import com.reporadar.common.api.Result;
import com.reporadar.modules.pipeline.service.PipelineService;
import com.reporadar.modules.pipeline.vo.PipelineRunVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

/**
 * 一键出刊接口。
 * <p>
 * 挂在 /api/pipeline：它不属于任何一个 M 模块，是"把六个模块串起来"的那一层，
 * 所以物理上单独一个前缀，不塞进 /api/collect 或 /api/admin。
 */
@Tag(name = "09-一键出刊", description = "整链编排：M1→M2→M3→M5→M4→M8，失败即停并逐步记录")
@RestController
@RequestMapping("/api/pipeline")
@RequiredArgsConstructor
public class PipelineController {

    private final PipelineService pipelineService;

    @Operation(summary = "一键跑完整条链并发布",
            description = "同步执行，跑完才返回（正常 1~5 分钟，M5 最慢）。"
                    + "已经在跑时返回 status=BUSY，不会并发跑第二遍。"
                    + "某一步失败就停，后面步骤记为 SKIPPED，已完成的步骤不回滚")
    @PostMapping("/run")
    public Result<PipelineRunVO> run(
            @Parameter(description = "出刊日期，yyyy-MM-dd，不传默认今天")
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @Parameter(description = "是否强制重新生成项目卡，默认 false（已有卡跳过，省 token）")
            @RequestParam(required = false, defaultValue = "false") boolean force) {
        return Result.ok(pipelineService.run(date, force, "MANUAL"));
    }

    @Operation(summary = "最近一次整链状态",
            description = "只存在内存里，进程重启就没了；"
                    + "running=true 表示正在跑（此时只看得到上一次的结果）。"
                    + "真值在库里：rr_daily_issue.publish_status")
    @GetMapping("/status")
    public Result<PipelineRunVO> status() {
        // running 单独不返回，前端用 lastRun 是否有 endTime 判断"是否跑完"，
        // 少一个字段就少一个和前端对不齐的地方
        return Result.ok(pipelineService.lastRun());
    }
}
