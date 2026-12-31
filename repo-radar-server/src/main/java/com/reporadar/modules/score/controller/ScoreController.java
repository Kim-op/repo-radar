package com.reporadar.modules.score.controller;

import com.reporadar.common.api.Result;
import com.reporadar.modules.score.service.ScoreService;
import com.reporadar.modules.score.vo.DailyTrendVO;
import com.reporadar.modules.score.vo.ScoreItemVO;
import com.reporadar.modules.score.vo.ScoreResultVO;
import com.reporadar.modules.score.vo.SelectStatVO;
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

    @Operation(summary = "查询历史入选榜",
            description = "按「历史累计入选次数」排序，次数相同再按 star、仓库 id。"
                    + "数据来自 V3 统计表（rr_repo_score 的物化结果），每轮评分结束自动刷新")
    @GetMapping("/select-stat")
    public Result<List<SelectStatVO>> selectStat(
            @Parameter(description = "返回条数，默认 20，上限 200")
            @RequestParam(required = false) Integer limit) {
        return Result.ok(scoreService.selectStat(limit));
    }

    @Operation(summary = "重算历史入选统计",
            description = "按 rr_repo_score 的真值整表重灌统计表。补跑历史数据后调一次，不改评分也能把统计补齐；"
                    + "重复调用幂等")
    @PostMapping("/select-stat/rebuild")
    public Result<Integer> rebuildSelectStat() {
        // 返回重算后的仓库条数，方便一眼判断"到底统计到了几个仓库"
        return Result.ok(scoreService.rebuildSelectStat());
    }

    @Operation(summary = "每日评分趋势",
            description = "按评分日期聚合：当日候选数、入选数、入选均分，首页柱状图用；默认最近 14 个评分日")
    @GetMapping("/daily-trend")
    public Result<List<DailyTrendVO>> dailyTrend(
            @Parameter(description = "最多返回多少个评分日，默认 14，上限 90")
            @RequestParam(required = false) Integer days) {
        return Result.ok(scoreService.dailyTrend(days));
    }
}