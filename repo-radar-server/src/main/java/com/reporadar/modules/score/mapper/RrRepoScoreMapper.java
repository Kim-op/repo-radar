package com.reporadar.modules.score.mapper;

import com.mybatisflex.core.BaseMapper;
import com.reporadar.modules.score.entity.RrRepoScore;
import com.reporadar.modules.score.vo.DailyTrendVO;
import com.reporadar.modules.score.vo.ScoreItemVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDate;
import java.util.List;

/**
 * 评分表 Mapper。
 * <p>
 * 和 M2 的教训保持一致：一张表一个 Mapper。
 * rr_repo_score 只在 score 模块用，所以放在 modules/score/mapper 下没有问题；
 * 如果哪天别的模块也要读它，就把方法搬去那个更早的模块，别新建同名 Mapper
 * （MyBatis 的 bean 名只看简单类名，两个 RrRepoScoreMapper 会直接启动失败）。
 */
@Mapper
public interface RrRepoScoreMapper extends BaseMapper<RrRepoScore> {

    /**
     * 按"仓库 + 日期 + 规则版本"查这一次的评分记录。
     * <p>
     * 三个字段正好是表上的唯一键 uk_repo_score_date_version，
     * 所以最多返回一条，这是幂等 upsert 的基础：先查、有就更新、没有才插入。
     */
    @Select("""
            SELECT * FROM rr_repo_score
            WHERE repo_id = #{repoId}
              AND score_date = #{scoreDate}
              AND score_rule_version = #{ruleVersion}
            LIMIT 1
            """)
    RrRepoScore selectByRepoDateVersion(@Param("repoId") Long repoId,
                                        @Param("scoreDate") LocalDate scoreDate,
                                        @Param("ruleVersion") String ruleVersion);

    /**
     * 把某天、某版本的入选标记全部清零。
     * <p>
     * 为什么每轮都要先清：候选集每天都在变，昨天入选的仓库今天可能压根没进来。
     * 它的旧记录还在表里（selected=1），如果不清，前端按 selected 查就会查到"今天入选但今天没评分"的幽灵数据。
     * 清零之后再按本轮排名重新置位，语义才干净。
     * <p>
     * 注意这里带 ruleVersion 条件：换版本后新旧两套结果要能共存，
     * 清旧版本的数据会把历史对比的底稿一起清掉。
     */
    @Update("""
            UPDATE rr_repo_score
            SET selected = 0
            WHERE score_date = #{scoreDate}
              AND score_rule_version = #{ruleVersion}
            """)
    int resetSelected(@Param("scoreDate") LocalDate scoreDate,
                      @Param("ruleVersion") String ruleVersion);

    /**
     * 按名次查当日榜单（接口返回用）。
     * <p>
     * 排序和 Java 里的 ScoreRanker 必须完全一致，否则会出现"接口顺序和库里 selected 对不上"：
     * selected 优先（前 10 个永远是 1）→ 总分降序 → star 降序 → repo_id 升序。
     * 这三级别名写两遍是有意的冗余：SQL 排序发生在数据库，Java 排序发生在内存，
     * 两边口径一旦不一致，最容易出的就是"第 10 名和第 11 名来回跳"。
     */
    @Select("""
            SELECT s.repo_id,
                   r.full_name,
                   r.language,
                   r.star_count,
                   s.heat_score,
                   s.health_score,
                   s.learning_score,
                   s.risk_penalty,
                   s.total_score,
                   s.selected
            FROM rr_repo_score s
            JOIN rr_repo r ON r.id = s.repo_id
            WHERE s.score_date = #{scoreDate}
              AND s.score_rule_version = #{ruleVersion}
              AND r.deleted = 0
            ORDER BY s.selected DESC, s.total_score DESC, r.star_count DESC, s.repo_id ASC
            LIMIT #{limit}
            """)
    List<ScoreItemVO> selectRanked(@Param("scoreDate") LocalDate scoreDate,
                                   @Param("ruleVersion") String ruleVersion,
                                   @Param("limit") int limit);

    /**
     * 按评分日期聚合趋势（首页柱状图）。
     * <p>
     * 一次 GROUP BY 把"每天评了多少、入选多少、入选均分多少"全算出来，
     * 不在 Java 里循环查每天的榜单——日期一多就是 N 次 SQL。
     * 只统计当前规则版本：换版本后新旧分数不可比，趋势图混在一起会误导。
     * 排序在 SQL 里按日期升序，前端直接从左到右画；"只取最近 N 天"在 Service 里截，
     * 因为 MySQL 版本不同时子查询 + LIMIT 的写法容易写拧，数据量小，截最后 N 条最直白。
     */
    @Select("""
            SELECT score_date AS date,
                   COUNT(*) AS scored_count,
                   SUM(CASE WHEN selected = 1 THEN 1 ELSE 0 END) AS selected_count,
                   ROUND(AVG(CASE WHEN selected = 1 THEN total_score END), 2) AS avg_total
            FROM rr_repo_score
            WHERE score_rule_version = #{ruleVersion}
            GROUP BY score_date
            ORDER BY score_date ASC
            """)
    List<DailyTrendVO> selectDailyTrend(@Param("ruleVersion") String ruleVersion);
}