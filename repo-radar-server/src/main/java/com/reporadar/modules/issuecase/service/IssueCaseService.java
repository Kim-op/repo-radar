package com.reporadar.modules.issuecase.service;

import com.reporadar.modules.issuecase.vo.CaseVO;
import com.reporadar.modules.issuecase.vo.FetchResultVO;

import java.time.LocalDate;
import java.util.List;

/**
 * 排障分析服务（M5）。
 * <p>
 * 两个动作：fetch 负责"从 GitHub 拉数据并成案"，cases 负责"读出来给人看"。
 * 两个动作分开，是因为前者要联网、可能失败、跑一次几十秒；
 * 后者只是查库，接口可以随便调。
 */
public interface IssueCaseService {

    /**
     * 对某日入选的项目执行一次排障采集与成案。
     *
     * @param date 分析日期（对应 rr_repo_score.score_date），为空默认今天
     * @return 本次执行摘要（各类计数 + 各档位分布）
     */
    FetchResultVO fetch(LocalDate date);

    /**
     * 查某日入选项目的排障案例。
     *
     * @param date   日期，为空默认今天
     * @param repoId 只查某个仓库（为空则查当日全部入选仓库）
     */
    List<CaseVO> cases(LocalDate date, Long repoId);
}