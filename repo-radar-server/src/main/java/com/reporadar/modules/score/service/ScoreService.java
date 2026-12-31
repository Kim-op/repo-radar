package com.reporadar.modules.score.service;

import com.reporadar.modules.score.vo.DailyTrendVO;
import com.reporadar.modules.score.vo.ScoreItemVO;
import com.reporadar.modules.score.vo.ScoreResultVO;
import com.reporadar.modules.score.vo.SelectStatVO;

import java.time.LocalDate;
import java.util.List;

/**
 * 评分服务（M3）。
 */
public interface ScoreService {

    /**
     * 对某一天清洗通过的仓库打分、排名、选出前 N 并落库。
     *
     * @param date 评分日期，传 null 表示今天
     * @return 本轮汇总（候选数、入选数、权重、名单摘要、耗时）
     */
    ScoreResultVO score(LocalDate date);

    /**
     * 查某一天的榜单。
     *
     * @param date  日期，传 null 表示今天
     * @param limit 取前多少条，传 null 用配置里的 select-count
     */
    List<ScoreItemVO> ranking(LocalDate date, Integer limit);

    /**
     * 查"历史入选次数"榜（V3 统计表）。
     *
     * @param limit 取前多少条，传 null 用默认 20，上限 200
     */
    List<SelectStatVO> selectStat(Integer limit);

    /**
     * 按 rr_repo_score 的真值整表重算统计表。
     * <p>
     * 每轮评分结束会自动调一次；这里单独暴露是因为历史数据是补跑出来的
     * （先有评分、后建统计表），得有一个"不改评分也能把统计补齐"的入口。
     *
     * @return 重算后的行数
     */
    int rebuildSelectStat();

    /**
     * 每日评分趋势（首页柱状图），按日期升序返回最近 days 个评分日。
     *
     * @param days 最多返回多少天，传 null 用默认 14，上限 90
     */
    List<DailyTrendVO> dailyTrend(Integer days);
}