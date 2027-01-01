package com.reporadar.modules.collect.rule;

/**
 * 7 日 star 增量的基线折算。
 * <p>
 * 作用：把「某条快照 vs 它找到的基线」折算成标准 7 天口径，好让热度分（{@code HeatRule}）
 * 不会因为历史快照缺了某一天就整片归零。
 * <p>
 * 为什么需要它：采集写快照时原本只认「正好 7 天前那一天」。本地手动跑、服务停一天、
 * GitHub 限流跳过，那一天就是空的，于是全体仓库的 7 日增量都是 0，热度分只剩 fork 那 20% 权重，
 * 总分会从 80 分档整体掉到 60 分档 —— 2027-01-01 那天就是这么塌的。
 * <p>
 * 折算规则（跨度 = 今天 - 基线日期）：
 * <ul>
 *   <li>跨度 7 天：直接取原始增量；</li>
 *   <li>跨度 3~28 天：按 {@code 增量 × 7 / 跨度} 折算，并四舍五入；</li>
 *   <li>跨度 &lt; 3 天：样本太短，一天的抖动会被放大成 7 天，宁可当作没有基线；</li>
 *   <li>跨度 &gt; 28 天：基线太老，折算等于用一个月前的热度冒充本周，也当作没有基线。</li>
 * </ul>
 * 掉星（增量为负）照样返回负值：是不是该扣分由评分规则决定，这里不做业务判断。
 */
public final class SnapshotBaseline {

    /** 标准口径天数 */
    public static final int WINDOW_DAYS = 7;

    /** 可折算的最小跨度：低于它，一天的波动会被放大成一周 */
    public static final int MIN_SPAN_DAYS = 3;

    /** 可折算的最大跨度：高于它，基线太老，折算失去意义 */
    public static final int MAX_SPAN_DAYS = 28;

    private SnapshotBaseline() {
    }

    /**
     * 按实际跨度把增量折算成 7 天口径。
     *
     * @param todayStar 今天的 star 数
     * @param baseStar  基线快照的 star 数，缺失（null）视为不可用
     * @param spanDays  今天与基线之间的实际天数
     * @return 折算后的 7 日增量；跨度不可信或基线缺失时返回 null（表示"没有可用基线"）
     */
    public static Integer estimate7d(int todayStar, Integer baseStar, int spanDays) {
        if (baseStar == null || spanDays < MIN_SPAN_DAYS || spanDays > MAX_SPAN_DAYS) {
            return null;
        }
        int raw = todayStar - baseStar;
        if (spanDays == WINDOW_DAYS) {
            return raw;
        }
        return (int) Math.round(raw * (double) WINDOW_DAYS / spanDays);
    }

    /**
     * 仓库还没活满 7 天时的 7 日增量：直接等于它现在的 star 数。
     * <p>
     * 道理很直白：仓库是 3 天前才建的，那它这 3 天攒的每一颗星都发生在 7 天窗口里，
     * 累计 star 就是"窗口内的增量"，不需要也不可能有更早的基线。
     * <p>
     * 这个兜底对本站尤其重要：做的是"新项目观察站"，候选里一大半是最近几天刚建、
     * 历史快照只有一两条的仓库。只按"跨度够不够 7 天"判断，会把最热的那批新人直接判成热度 0。
     *
     * @param starCount     当前 star 数
     * @param repoCreatedAt 仓库在 GitHub 上的创建时间，可能为空
     * @param today         今天
     * @return 7 日增量；仓库活得比窗口久或创建时间缺失时返回 null
     */
    public static Integer newborn(int starCount, java.time.LocalDate repoCreatedAt, java.time.LocalDate today) {
        if (repoCreatedAt == null || today == null) {
            return null;
        }
        long age = java.time.temporal.ChronoUnit.DAYS.between(repoCreatedAt, today);
        if (age < 0 || age > WINDOW_DAYS) {
            return null;
        }
        return Math.max(0, starCount);
    }
}
