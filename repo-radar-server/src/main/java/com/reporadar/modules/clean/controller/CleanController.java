package com.reporadar.modules.clean.controller;

import com.reporadar.common.api.Result;
import com.reporadar.modules.clean.service.CleanService;
import com.reporadar.modules.clean.vo.CleanItemVO;
import com.reporadar.modules.clean.vo.CleanResultVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

/**
 * 清洗模块接口（M2）。
 * <p>
 * 路径前缀 /api/clean/** 与 OpenApiConfig 里的 03-clean 分组对应，
 * 新增接口不用回头改分组配置。
 */
@Tag(name = "清洗 M2", description = "候选仓库规范化与过滤")
@RestController
@RequestMapping("/api/clean")
@RequiredArgsConstructor
public class CleanController {

    private final CleanService cleanService;

    @Operation(summary = "手动触发一次清洗",
            description = "对指定日期的候选跑规则链并落库。重复触发是幂等的：同一仓库同一天只保留一条结论")
    @PostMapping("/run")
    public Result<CleanResultVO> run(
            @Parameter(description = "清洗日期，格式 yyyy-MM-dd，不传默认今天")
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        // 日期为空直接交给 service 兜底，controller 只负责协议转换，不写业务判断
        return Result.ok(cleanService.clean(date));
    }

    @Operation(summary = "查询某日清洗结果",
            description = "不传 date 默认查今天；passed 不传表示通过和拒绝都要，true 只看通过，false 只看被拒")
    @GetMapping("/results")
    public Result<List<CleanItemVO>> results(
            @Parameter(description = "日期，格式 yyyy-MM-dd，默认今天")
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @Parameter(description = "是否通过：true 通过 / false 被拒 / 不传 全部")
            @RequestParam(required = false) Boolean passed) {
        return Result.ok(cleanService.listResults(date, passed));
    }
}