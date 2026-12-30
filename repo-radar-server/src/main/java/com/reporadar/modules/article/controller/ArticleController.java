package com.reporadar.modules.article.controller;

import com.reporadar.common.api.Result;
import com.reporadar.modules.article.service.ArticleService;
import com.reporadar.modules.article.vo.ArticleVO;
import com.reporadar.modules.article.vo.GenerateResultVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

/**
 * 项目卡生成接口（M4）。
 * <p>
 * 路径前缀 /api/article 已在 OpenApiConfig 的 06-article 分组里配置，
 * Knife4j 文档页直接能看到这三个接口。
 */
@Tag(name = "06-项目卡生成", description = "Writer+Critic 两段式生成开源项目观察卡")
@RestController
@RequestMapping("/api/article")
@RequiredArgsConstructor
public class ArticleController {

    private final ArticleService articleService;

    @Operation(summary = "生成当天（或指定日期）入选仓库的项目卡",
            description = "对 M3 入选的每个仓库：组装证据包 → Writer 写卡 → Critic 复核 → 打回重写最多 N 轮。"
                    + "已存在卡片默认跳过，force=true 强制重新生成。")
    @PostMapping("/generate")
    public Result<GenerateResultVO> generate(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false, defaultValue = "false") boolean force,
            @RequestParam(required = false) Long repoId) {
        return Result.ok(articleService.generate(date, force, repoId));
    }

    @Operation(summary = "按日期查询项目卡列表", description = "按刊期展示顺序返回，highlights 已解析为数组")
    @GetMapping("/list")
    public Result<List<ArticleVO>> list(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return Result.ok(articleService.listByDate(date));
    }

    @Operation(summary = "项目卡详情", description = "额外返回该仓库的 M5 排障案例作为证据来源")
    @GetMapping("/{id}")
    public Result<ArticleVO> detail(@PathVariable Long id) {
        return Result.ok(articleService.detail(id));
    }
}