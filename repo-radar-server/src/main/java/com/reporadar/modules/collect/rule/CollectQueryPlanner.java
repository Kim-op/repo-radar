package com.reporadar.modules.collect.rule;

import com.reporadar.config.RadarProperties;

import java.time.LocalDate;
import java.util.List;

/**
 * 采集查询计划器：把"今天该发哪几条 GitHub 搜索、每条要多少条"这件事，从服务里抽出来单独算。
 * <p>
 * 为什么单独抽一个类而不是写在 CollectServiceImpl 里：
 * 1）这段逻辑是纯函数（日期进、查询串出），不碰网络也不碰库，可以直接单测；
 * 2）原来的两渠道逻辑是"各取一半"（candidateSize/2），一天两天看着没问题，
 *    但 30 天窗口每天只滑动一天，按 star 倒序取前 50 的结果几乎是同一批仓库 ——
 *    实测 4 天 201 条候选只对应 62 个不同仓库，等于"每天新项目"这句话不成立；
 * 3）三档配额（当日新建 / 本周新建 / 活跃老项目）的配比需要反复调，抽出来才好改、好测。
 */
public final class CollectQueryPlanner {

    /**
     * 一条渠道计划。
     *
     * @param tier  档位名（NEW / WEEK / ACTIVE），只用于日志和排障，不参与查询
     * @param query GitHub 搜索语法串
     * @param quota 本档最多往候选池里放多少条（不是请求条数，是"允许新进"的上限）
     */
    public record QueryPlan(String tier, String query, int quota) {
    }

    private CollectQueryPlanner() {
    }

    /**
     * 三档配额计划。
     * <p>
     * 三档的顺序是有意的：**新 → 次新 → 老**。合并候选池时"先到先得"，后面的档位撞到已入池的仓库会被丢弃，
     * 所以把最新的放最前面，能保证"当日新建"的项目一定占到位置，而不是被老项目的 star 优势挤掉。
     * <p>
     * 配额总和可能超过 candidateSize（比如用户把三档都调大），这里从**最老的档位**开始往回削：
     * 宁可少放几个老项目，也要保住"新面孔"的名额 —— 这正是这次改造要解决的问题。
     */
    public static List<QueryPlan> triTier(LocalDate today, RadarProperties.Collect cfg,
                                          int minStarActive, int candidateSize) {
        LocalDate newFrom = today.minusDays(Math.max(cfg.getNewDays(), 0));
        LocalDate weekFrom = today.minusDays(Math.max(cfg.getWeekDays(), 0));
        LocalDate activeFrom = today.minusDays(Math.max(cfg.getActiveDays(), 0));

        int[] quotas = {Math.max(cfg.getQuotaNew(), 0), Math.max(cfg.getQuotaWeek(), 0), Math.max(cfg.getQuotaActive(), 0)};
        int total = quotas[0] + quotas[1] + quotas[2];
        for (int i = quotas.length - 1; i >= 1 && total > candidateSize; i--) {
            int cut = Math.min(quotas[i], total - candidateSize);
            quotas[i] -= cut;
            total -= cut;
        }
        // 只剩第一档还超标：说明配额配置本身大于候选池，直接按池子大小封顶
        if (total > candidateSize) {
            quotas[0] = Math.max(candidateSize, 0);
        }

        return List.of(
                new QueryPlan("NEW", "created:>=" + newFrom + " fork:false", quotas[0]),
                new QueryPlan("WEEK", "created:>=" + weekFrom + " fork:false", quotas[1]),
                new QueryPlan("ACTIVE", "pushed:>" + activeFrom + " stars:>=" + minStarActive + " fork:false", quotas[2]));
    }
}
