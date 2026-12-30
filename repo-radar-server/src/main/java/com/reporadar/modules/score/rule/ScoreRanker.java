package com.reporadar.modules.score.rule;

import java.util.Comparator;

/**
 * 排名规则：把"总分高"变成一个**全序**（任意两个都能分出先后）。
 * <p>
 * 为什么必须是全序：验收标准里有一条"重跑结果可复现"。
 * 如果只用 total 排序，两个仓库同分时它们的先后取决于 list 的初始顺序
 * （也就是 SQL 的返回顺序，MySQL 不保证稳定），换一次执行计划就可能换一批入选项目——
 * 这种"偶尔不同"最难排查，事后完全没法解释。
 * <p>
 * 所以补两级 tie-break：
 * ① 同分比 star 数（更多人关注的那个优先级更高，直观且合理）；
 * ② 再同就比 repo_id 升序（数据库自增主键，哥几个不可能重复，等于给了一个绝对唯一的锚）。
 * 有了第三级，排序结果在数学上就是唯一的，重跑必然一致。
 */
public final class ScoreRanker {

    private ScoreRanker() {
        // 纯工具类，不需要实例，私有构造挡住 new
    }

    /** 名次顺序：总分降序 → star 降序 → repo_id 升序 */
    public static final Comparator<ScoredRepo> ORDER = (a, b) -> {
        int byTotal = Double.compare(b.total(), a.total());
        if (byTotal != 0) {
            return byTotal;
        }

        int starA = a.repo().getStarCount() == null ? 0 : a.repo().getStarCount();
        int starB = b.repo().getStarCount() == null ? 0 : b.repo().getStarCount();
        int byStar = Integer.compare(starB, starA);
        if (byStar != 0) {
            return byStar;
        }

        return Long.compare(a.repo().getId() == null ? 0 : a.repo().getId(),
                b.repo().getId() == null ? 0 : b.repo().getId());
    };
}