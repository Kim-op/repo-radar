package com.reporadar.modules.feedback.controller;

import com.reporadar.common.api.Result;
import com.reporadar.modules.feedback.service.FeedbackService;
import com.reporadar.modules.feedback.vo.FeedbackRequestVO;
import com.reporadar.modules.feedback.vo.FeedbackStateVO;
import com.reporadar.modules.feedback.vo.FeedbackSummaryVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

/**
 * 反馈接口（M7）。
 * <p>
 * 读者侧会调的只有 toggle / state；summary 与 exclusions 是后台和上游用的。
 * 路径前缀 /api/feedback 已在 OpenApiConfig 的 09-feedback 分组里配好。
 */
@Tag(name = "09-反馈", description = "读过/收藏/稍后读/不感兴趣，以及反馈概览与排除名单")
@RestController
@RequestMapping("/api/feedback")
@RequiredArgsConstructor
public class FeedbackController {

    private final FeedbackService feedbackService;

    @Operation(summary = "切换反馈", description = "同一类型再点一次是取消；返回切换后的全部状态")
    @PostMapping
    public Result<FeedbackStateVO> toggle(@RequestBody FeedbackRequestVO request) {
        return Result.ok(feedbackService.toggle(
                request.getRepoId(), request.getArticleId(), request.getFeedbackType()));
    }

    @Operation(summary = "自动记「读过」", description = "停留够久或滚到底时前端调用；幂等，用户在详情页取消过的不写")
    @PostMapping("/auto-read")
    public Result<FeedbackStateVO> autoRead(@RequestBody FeedbackRequestVO request) {
        return Result.ok(feedbackService.autoRead(request.getRepoId(), request.getArticleId()));
    }

    @Operation(summary = "仓库反馈状态", description = "详情页渲染按钮选中态")
    @GetMapping("/repo/{repoId}")
    public Result<FeedbackStateVO> state(@PathVariable Long repoId) {
        return Result.ok(feedbackService.state(repoId));
    }

    @Operation(summary = "某天反馈概览", description = "不传 date 用今天；后台概览卡用")
    @GetMapping("/summary")
    public Result<FeedbackSummaryVO> summary(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return Result.ok(feedbackService.summary(date));
    }

    @Operation(summary = "不感兴趣排除名单", description = "闭环保闭环：上游选品时排除这些仓库")
    @GetMapping("/exclusions")
    public Result<FeedbackSummaryVO> exclusions() {
        return Result.ok(feedbackService.exclusions());
    }
}