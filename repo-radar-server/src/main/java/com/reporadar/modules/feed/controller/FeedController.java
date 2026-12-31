package com.reporadar.modules.feed.controller;

import com.reporadar.common.api.Result;
import com.reporadar.modules.feed.service.FeedService;
import com.reporadar.modules.feed.vo.DailyFeedVO;
import com.reporadar.modules.feed.vo.RepoFeedDetailVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

/**
 * 推文流接口（M6）。
 * <p>
 * 全是 GET、全是只读，因此不需要登录也不需要防重：读者侧接口越简单越好。
 * 路径前缀 /api/feed 已在 OpenApiConfig 的 07-feed 分组里配好。
 */
@Tag(name = "07-推文流", description = "按日期的观察流、项目详情、排障案例与证据")
@RestController
@RequestMapping("/api/feed")
@RequiredArgsConstructor
public class FeedController {

    private final FeedService feedService;

    @Operation(summary = "有内容的日期列表", description = "只返回已发布（PUBLISHED）的刊期日期，倒序")
    @GetMapping("/dates")
    public Result<List<LocalDate>> dates() {
        return Result.ok(feedService.dates());
    }

    @Operation(summary = "某一期的推文内容",
            description = "不传 date 返回最新一期；该日未发布时返回空列表 + emptyReason，不是错误")
    @GetMapping("/daily")
    public Result<DailyFeedVO> daily(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return Result.ok(feedService.daily(date));
    }

    @Operation(summary = "项目详情",
            description = "仓库信息 + 当期评分 + 当期卡片 + 排障案例（每个案例带证据列表与原文链接）")
    @GetMapping("/repo/{repoId}")
    public Result<RepoFeedDetailVO> repoDetail(
            @PathVariable Long repoId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return Result.ok(feedService.repoDetail(repoId, date));
    }
}