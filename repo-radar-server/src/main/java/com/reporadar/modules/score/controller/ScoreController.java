package com.reporadar.modules.score.controller;

import com.reporadar.common.api.Result;
import com.reporadar.modules.score.service.ScoreService;
import com.reporadar.modules.score.vo.ScoreItemVO;
import com.reporadar.modules.score.vo.ScoreResultVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

/**
 * 评分模块接口（M3）。
 * <p>
 * 路径前缀 /api/score/** 与 OpenApiConfig 里的 04-score 分组对应。
 */
@Tag(name = "评分 M3", description = "仓库打分、排名与每日入选")
@RestController
@RequestMapping("/api/score")
@RequiredArgsConstructor
public class ScoreController {

    private final ScoreService scoreService;

    @Operation(summary = "手动触发一次评分",
            description = "读取当日清洗通过的仓库，按配置权重打分排序，选出前 N 个落库。重复触发是幂等的："
                    + "同一仓库同一天同一规则版本只保留一条记录，入选标记每轮重算")
    @PostMapping("/run")
    public Result<ScoreResultVO> run(
            @Parameter(description = "评分日期，格式 yyyy-MM-dd，不传默认今天")
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        // controller 只做协议转换：日期为空交给 service 兜底，不在这里判断"今天还是昨天"
        return Result.ok(scoreService.score(date));
    }

    @Operation(summary = "查询某日榜单",
            description = "默认返回配置的入选数量（10 条），按「入选 → 总分 → star → id」排序")
    @GetMapping("/ranking")
    public Result<List<ScoreItemVO>> ranking(
            @Parameter(description = "日期，格式 yyyy-MM-dd，默认今天")
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @Parameter(description = "返回条数，默认取配置 select-count")
            @RequestParam(required = false) Integer limit) {
        return Result.ok(scoreService.ranking(date, limit));
    }
}