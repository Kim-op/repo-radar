package com.reporadar.modules.score.rule;

import com.reporadar.config.RadarProperties;
import com.reporadar.modules.collect.entity.RrRepo;
import com.reporadar.modules.collect.entity.RrRepoDailySnapshot;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * 评分上下文：规则需要的一切输入都从这里拿，规则自己不去查库、不去读 Spring 容器。
 * <p>
 * 这样做的好处和 M2 的 CleanContext 一样——规则变成纯函数，
 * 18 个单测不用启 Spring、不用连数据库，直接 new 一个上下文就能验。
 * <p>
 * 这里比 M2 多带了一个 baseline（当日归一化基准）：因为热度分要做相对排名，
 * 单条数据自己的信息不够，必须知道"今天的最高分是多少"。
 */
public record ScoreContext(
        /** 仓库基础信息（star、fork、issue、描述、语言…） */
        RrRepo repo,
        /** 当日快照，算增量用；可能为 null（某仓库当天有候选但没快照） */
        RrRepoDailySnapshot snapshot,
        /** 评分基准日，所有"距今天数"都相对它算，方便回放历史日期 */
        LocalDate today,
        /** 评分配置（权重、扣分上限、版本号） */
        RadarProperties.Score cfg,
        /** 当日候选集的归一化基准 */
        ScoreBaseline baseline) {

    /**
     * 7 日新增 Star，拿不到就当 0。
     * <p>
     * 这里把 null 统一收成 0，而不是让每条规则自己判空：
     * 判空逻辑写一遍就够了，写多了必然有一处漏掉，然后在线上抛个 NPE。
     * 注意 0 和 null 在这里语义等价是合理的——"没有增量数据"和"没有涨"，对热度分的贡献都是零。
     */
    public int starIncrement7d() {
        if (snapshot == null || snapshot.getStarIncrement7d() == null) {
            return 0;
        }
        // 增量理论上不会为负（star 可能被取消，但极端情况要防），负数按 0 处理，避免污染归一化
        return Math.max(0, snapshot.getStarIncrement7d());
    }

    /**
     * 距最近一次推送多少天。
     * <p>
     * pushedAt 为空说明这条数据不完整，返回 Integer.MAX_VALUE 让它落到"最差档"，
     * 比返回 0（最活跃）安全：脏数据不该被当成好项目。
     */
    public long daysSincePush() {
        if (repo.getPushedAt() == null) {
            return Long.MAX_VALUE;
        }
        long days = ChronoUnit.DAYS.between(repo.getPushedAt().toLocalDate(), today);
        // GitHub 的时间可能是未来时间（时区/脏数据），负数按 0 天处理，避免"负的天数"被当成最好
        return Math.max(0, days);
    }

    /** 仓库创建至今多少天，用来判断"是不是太新"；拿不到时间返回 0，会落到最新档 */
    public long daysSinceCreate() {
        if (repo.getGithubCreatedAt() == null) {
            return 0;
        }
        long days = ChronoUnit.DAYS.between(repo.getGithubCreatedAt().toLocalDate(), today);
        return Math.max(0, days);
    }
}