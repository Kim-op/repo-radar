package com.reporadar.modules.admin.controller;

import com.reporadar.common.api.Result;
import com.reporadar.modules.admin.service.AdminService;
import com.reporadar.modules.article.service.impl.QuickReadBackfillService;
import com.reporadar.modules.admin.vo.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 审核后台接口（M8）。
 * <p>
 * 全部挂 /api/admin，和读者侧的 /api/feed 物理隔开——以后加登录拦截器时，
 * 只要拦 /api/admin/** 这一个前缀，不需要动读者接口。
 */
@Tag(name = "08-审核后台", description = "刊期明细、发布下架、单卡审核、重新生成")
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController {

    private final AdminService adminService;
    /** 速读回填是一次性运维动作，直接走独立 service，不塞进 AdminService 的业务方法里 */
    private final QuickReadBackfillService quickReadBackfillService;

    @Operation(summary = "刊期列表", description = "按日期倒序，带通过/待审/驳回三个计数")
    @GetMapping("/issues")
    public Result<List<AdminIssueVO>> issues(@RequestParam(defaultValue = "10") int limit) {
        return Result.ok(adminService.issues(limit));
    }

    @Operation(summary = "刊期明细", description = "项目行 + 是否可发布 + 不可发布原因")
    @GetMapping("/issues/{issueId}")
    public Result<AdminIssueDetailVO> issueDetail(@PathVariable Long issueId) {
        return Result.ok(adminService.issueDetail(issueId));
    }

    @Operation(summary = "发布刊期", description = "要求至少一张 APPROVED；重复发布幂等")
    @PostMapping("/issues/{issueId}/publish")
    public Result<AdminIssueDetailVO> publish(@PathVariable Long issueId) {
        return Result.ok(adminService.publish(issueId));
    }

    @Operation(summary = "下架刊期", description = "退回 DRAFT 并清空发布时间；重复下架幂等")
    @PostMapping("/issues/{issueId}/unpublish")
    public Result<AdminIssueDetailVO> unpublish(@PathVariable Long issueId) {
        return Result.ok(adminService.unpublish(issueId));
    }

    @Operation(summary = "单卡审核", description = "PASS 通过 / REJECT 驳回（原因必填）")
    @PostMapping("/articles/{articleId}/review")
    public Result<ReviewResultVO> review(@PathVariable Long articleId,
                                         @RequestBody ReviewRequestVO request) {
        return Result.ok(adminService.review(articleId, request.getDecision(), request.getRejectReason()));
    }

    @Operation(summary = "重新生成某张卡", description = "调用 M4 生成入口，只跑这一个仓库；生成后状态回 PENDING")
    @PostMapping("/items/{itemId}/regenerate")
    public Result<AdminItemVO> regenerate(@PathVariable Long itemId) {
        return Result.ok(adminService.regenerate(itemId));
    }

    @Operation(summary = "回填历史卡速读", description = "把已 APPROVED 但没有速读的老卡压成 3 句写回，幂等；"
            + "dryRun=true 只跑模型不落库，limit 控制这一批处理几张")
    @PostMapping("/articles/quick-read/backfill")
    public Result<QuickReadBackfillService.BackfillResult> backfillQuickRead(
            @RequestParam(defaultValue = "false") boolean dryRun,
            @RequestParam(defaultValue = "0") int limit) {
        return Result.ok(quickReadBackfillService.backfill(dryRun, limit));
    }
}