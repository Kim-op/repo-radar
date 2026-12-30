package com.reporadar.modules.issuecase.controller;

import com.reporadar.common.api.Result;
import com.reporadar.modules.issuecase.service.IssueCaseService;
import com.reporadar.modules.issuecase.vo.CaseVO;
import com.reporadar.modules.issuecase.vo.FetchResultVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

/**
 * 排障分析接口（M5）。
 * <p>
 * 路径前缀 /api/issuecase/** 对应 OpenApiConfig 里的 05-issue-case 分组。
 * 这个模块是唯一"跑一次要几十秒、还会吃 GitHub 配额"的接口，所以触发放在 POST，
 * 查询放在 GET——语义上就把"改状态"和"读数据"分开了。
 */
@Tag(name = "排障 M5", description = "Issue/PR/Commit 采集、关联分级、排障案例与证据")
@RestController
@RequestMapping("/api/issuecase")
@RequiredArgsConstructor
public class IssueCaseController {

    private final IssueCaseService issueCaseService;

    @Operation(summary = "对当日入选项目执行排障分析",
            description = "拉当日 selected=1 的仓库的 Issue/PR/Commit，做关联分级，产出 2~3 个案例及证据。"
                    + "幂等：重复触发只会更新已有记录，不会重复插入 Issue/PR/Commit")
    @PostMapping("/fetch")
    public Result<FetchResultVO> fetch(
            @Parameter(description = "分析日期，格式 yyyy-MM-dd，不传默认今天")
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return Result.ok(issueCaseService.fetch(date));
    }

    @Operation(summary = "查询排障案例",
            description = "默认返回当日入选项目的全部案例，按证据等级排序；带 repoId 则只看这一个仓库")
    @GetMapping("/cases")
    public Result<List<CaseVO>> cases(
            @Parameter(description = "日期，格式 yyyy-MM-dd，默认今天")
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @Parameter(description = "仓库主键，不传则查当日全部入选仓库")
            @RequestParam(required = false) Long repoId) {
        return Result.ok(issueCaseService.cases(date, repoId));
    }

}