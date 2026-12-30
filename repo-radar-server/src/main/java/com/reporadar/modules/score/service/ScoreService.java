package com.reporadar.modules.score.service;

import com.reporadar.modules.score.vo.ScoreItemVO;
import com.reporadar.modules.score.vo.ScoreResultVO;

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
}