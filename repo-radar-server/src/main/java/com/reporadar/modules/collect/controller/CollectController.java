package com.reporadar.modules.collect.controller;

import com.reporadar.common.api.Result;
import com.reporadar.modules.collect.service.CollectService;
import com.reporadar.modules.collect.vo.CandidateVO;
import com.reporadar.modules.collect.vo.CollectResultVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

/**
 * 采集模块接口（M1）。
 * <p>
 * 路径前缀 /api/collect/** 与 OpenApiConfig 里的分组一一对应，
 * 新增接口不用再去改分组配置。
 */
@Tag(name = "采集 M1", description = "候选仓库拉取与每日快照")
@RestController
@RequestMapping("/api/collect")
@RequiredArgsConstructor
public class CollectController {

    private final CollectService collectService;

    @Operation(summary = "手动触发一次采集",
            description = "按今天日期拉取候选并落库。重复触发是幂等的：已有仓库做更新，已有快照和候选记录跳过")
    @PostMapping("/trigger")
    public Result<CollectResultVO> trigger() {
        return Result.ok(collectService.collectToday());
    }

    @Operation(summary = "查询某日候选列表", description = "不传 date 默认查今天，结果按来源名次排序")
    @GetMapping("/candidates")
    public Result<List<CandidateVO>> candidates(
            @Parameter(description = "日期，格式 yyyy-MM-dd，默认今天")
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return Result.ok(collectService.listCandidates(date == null ? LocalDate.now() : date));
    }
}