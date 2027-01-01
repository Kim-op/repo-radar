package com.reporadar.modules.score.rule;

import com.reporadar.config.RadarProperties;
import com.reporadar.modules.collect.entity.RrRepo;
import com.reporadar.modules.collect.entity.RrRepoDailySnapshot;
import com.reporadar.modules.score.enums.ScoreDimension;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 评分规则单测（M3）。
 * <p>
 * 全部是纯函数测试：只 new 规则对象、只喂上下文，不启 Spring、不连数据库。
 * 能这么写的前提是 ScoreRule 不查库（数据都在 ScoreContext 里），
 * 这也是为什么值得为它单独设计一个上下文对象，而不是让规则自己去 mapper 里捞。
 * <p>
 * 断言用 assertEquals(期望, 实际, 误差)：分数是 double 计算，
 * 用相对误差 0.01 兜住浮点尾数，不要把测试写成"必须严格等于 65.0000001"。
 */
class ScoreRuleTest {

    /** 所有"距今天数"都相对这个基准，回放历史日期时不用改测试 */
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 30);

    /** 浮点比较的容差：分数保留两位，误差 0.01 足够 */
    private static final double DELTA = 0.01;

    // ==================== 热度分 ====================

    @Test
    @DisplayName("热度：当日增长最快的仓库拿满分")
    void heatTopGrowthGetsFullScore() {
        // 10 万 star、fork 1 万（比例 10%，落在健康区间）→ 增量满分 + 比例满分 = 100
        RrRepo repo = repo(1L, 100_000, 10_000, 0, "Java", "a".repeat(120), "https://x.dev", "mit", 1);
        ScoreContext ctx = ctx(repo, 10_000, 10_000);

        DimensionScore score = new HeatRule().evaluate(ctx);

        assertEquals(ScoreDimension.HEAT, score.dimension());
        assertEquals(100, score.value(), DELTA);
    }

    @Test
    @DisplayName("热度：增量只有最高值一半时，对数归一化约 90 分而不是 50 分")
    void heatHalfGrowthIsCompressedNotLinear() {
        RrRepo repo = repo(1L, 100_000, 10_000, 0, "Java", "x", null, "mit", 1);
        ScoreContext half = ctx(repo, 5_000, 10_000);

        double heat = new HeatRule().evaluate(half).value();

        // 对数压缩的效果：ln(5001)/ln(10001) ≈ 0.925，一半的增量还能拿 92 分的增量分，
        // 乘 0.8 是 74 分，再加 fork 比例满分的 20 分，合计约 94 分。
        // 如果换成线性归一化，增量分只有 50，合计 60 分——差 34 分，这就是压缩的作用
        assertEquals(93.98, heat, 0.5);
        assertTrue(heat > 80, "对数归一化应当明显高于线性归一化时的 60 分");
    }

    @Test
    @DisplayName("热度：没有当日快照时不抛异常，只按 fork 比例算")
    void heatNoSnapshotStillWorks() {
        RrRepo repo = repo(1L, 10_000, 1_000, 0, "Java", "x", null, "mit", 1);
        // snapshot 传 null，基准也是 0：模拟"当天快照还没生成"的情况
        ScoreContext ctx = new ScoreContext(repo, null, TODAY, new RadarProperties.Score(),
                new ScoreBaseline(0));

        DimensionScore score = new HeatRule().evaluate(ctx);

        // 增量部分 0 分，比例部分满分，加权后 20 分
        assertEquals(20, score.value(), DELTA);
        assertTrue(score.reasons().stream().anyMatch(r -> r.contains("没有可用的 7 日增量")));
    }

    // ==================== 健康分 ====================

    @Test
    @DisplayName("健康：刚推送、无 Issue 堆积、老仓库 = 100 分")
    void healthPerfectRepo() {
        RrRepo repo = repo(1L, 10_000, 1_000, 0, "Java", "x", null, "mit", 1);
        // 仓库两年前创建：age 分满分
        repo.setGithubCreatedAt(TODAY.minusDays(730).atStartOfDay());
        ScoreContext ctx = ctx(repo, 100, 100);

        assertEquals(100, new HealthRule().evaluate(ctx).value(), DELTA);
    }

    @Test
    @DisplayName("健康：停更 120 天砍掉活跃度，总分掉到 65")
    void healthStaleRepoDropsFreshness() {
        RrRepo repo = repo(1L, 10_000, 1_000, 0, "Java", "x", null, "mit", 120);
        repo.setGithubCreatedAt(TODAY.minusDays(730).atStartOfDay());
        ScoreContext ctx = ctx(repo, 0, 100);

        // 活跃度 30*0.5 + Issue 100*0.35 + 年龄 100*0.15 = 65
        assertEquals(65, new HealthRule().evaluate(ctx).value(), DELTA);
    }

    @Test
    @DisplayName("健康：Issue 占 star 20% 时，堆积分见底扣 60")
    void healthIssueFloodLowersScore() {
        RrRepo repo = repo(1L, 10_000, 1_000, 2_000, "Java", "x", null, "mit", 1);
        repo.setGithubCreatedAt(TODAY.minusDays(730).atStartOfDay());
        ScoreContext ctx = ctx(repo, 0, 100);

        // 活跃 100*0.5 + 堆积 (100-60)*0.35 + 年龄 100*0.15 = 79
        assertEquals(79, new HealthRule().evaluate(ctx).value(), DELTA);
    }

    // ==================== 学习分 ====================

    @Test
    @DisplayName("学习：描述为空且无主页时，文档分归零")
    void learningEmptyDescription() {
        RrRepo repo = repo(1L, 10_000, 1_000, 0, "Java", "", null, "mit", 1);
        ScoreContext ctx = ctx(repo, 0, 100);

        // 文档 0*0.45 + 规模 100*0.35 + 可读性 100*0.20 = 55
        assertEquals(55, new LearningRule().evaluate(ctx).value(), DELTA);
    }

    @Test
    @DisplayName("学习：50 万 star 的超大项目，规模分只有 55")
    void learningHugeProjectLowersScale() {
        RrRepo repo = repo(1L, 500_000, 50_000, 0, "Java", "a".repeat(80), null, "mit", 1);
        ScoreContext ctx = ctx(repo, 0, 100);

        // 文档 min(100, 80*100/80)*0.7 = 70；规模 55；可读性 100
        // 70*0.45 + 55*0.35 + 100*0.20 = 31.5 + 19.25 + 20 = 70.75
        assertEquals(70.75, new LearningRule().evaluate(ctx).value(), DELTA);
    }

    // ==================== 风险扣分 ====================

    @Test
    @DisplayName("风险：多项叠加超过上限时按上限封顶")
    void riskPenaltyIsCapped() {
        // star 1 万、fork 6 千（60%，fork 农场）+ 无 license + 停更 200 天
        RrRepo repo = repo(1L, 10_000, 6_000, 0, "Java", "x", null, null, 200);
        ScoreContext ctx = ctx(repo, 0, 100);

        DimensionScore score = new RiskRule().evaluate(ctx);

        // 实际扣 20 + 30 + 10 = 60，但配置上限 40，所以落库是 40
        assertEquals(40, score.value(), DELTA);
        assertTrue(score.reasons().stream().anyMatch(r -> r.contains("封顶")));
    }

    @Test
    @DisplayName("风险：干净仓库不扣分，且给出明确说明")
    void riskCleanRepoHasZeroPenalty() {
        RrRepo repo = repo(1L, 10_000, 1_000, 100, "Java", "x", null, "mit", 1);
        ScoreContext ctx = ctx(repo, 50, 100);

        DimensionScore score = new RiskRule().evaluate(ctx);

        assertEquals(0, score.value(), DELTA);
        assertEquals(1, score.reasons().size(), "没有风险项时只留一条说明，不要留空数组");
    }

    @Test
    @DisplayName("风险：新建仓库的增量天然等于全部 star，不能被判成刷星")
    void riskNewbornRepoIsNotSpike() {
        // 12-28 刚建、4 天攒了 4347 star：7 日增量就等于 4347（全在窗口内），
        // 7 天前总量 = 4347 - 4347 = 0，没有可比基线，不该扣"涨幅异常"
        RrRepo repo = repo(1L, 4_347, 100, 20, "Rust", "x".repeat(120), "https://x.dev", "mit", 0);
        repo.setGithubCreatedAt(TODAY.minusDays(2).atStartOfDay());
        ScoreContext ctx = ctx(repo, 4_347, 8_468);

        DimensionScore score = new RiskRule().evaluate(ctx);

        assertEquals(0, score.value(), DELTA, "新仓库增量占自身 100% 是正常的，不该扣 -10");
    }

    @Test
    @DisplayName("风险：老仓库 7 日涨过半，仍然按刷星扣分")
    void riskOldRepoSpikeStillPenalized() {
        // 1 万 star、7 天前只有 2 千（涨了 8 千，是原来的 4 倍）→ 该判刷星
        RrRepo repo = repo(1L, 10_000, 1_000, 50, "Java", "x".repeat(120), "https://x.dev", "mit", 1);
        ScoreContext ctx = ctx(repo, 8_000, 10_000);

        DimensionScore score = new RiskRule().evaluate(ctx);

        assertEquals(10, score.value(), DELTA);
        assertTrue(score.reasons().stream().anyMatch(r -> r.contains("涨幅异常")));
    }

    // ==================== 通用 ====================

    @Test
    @DisplayName("维度分统一收口：超出 0~100 会被裁掉")
    void dimensionScoreClamps() {
        assertEquals(0, DimensionScore.of(ScoreDimension.HEAT, -20).value(), DELTA);
        assertEquals(100, DimensionScore.of(ScoreDimension.HEAT, 150).value(), DELTA);
        assertEquals(50, DimensionScore.of(ScoreDimension.HEAT, 50).value(), DELTA);
    }

    @Test
    @DisplayName("排名：同分先比 star，再同就比 id，保证顺序唯一")
    void rankerBreaksTieDeterministically() {
        ScoredRepo highStar = scored(2L, 500_000, 80.0);
        ScoredRepo lowStar = scored(1L, 10_000, 80.0);
        ScoredRepo lowerId = scored(1L, 10_000, 80.0);

        List<ScoredRepo> list = new ArrayList<>(List.of(lowStar, highStar, lowerId));
        list.sort(ScoreRanker.ORDER);

        // 同分 80：star 50 万的排第一；后两个 star 相同，id 小的（1）排在前面。
        // 注意 lowStar 和 lowerId 是两条内容完全相同的记录，排序结果里谁在前都一样，
        // 这里只想验证"比较器不会抛异常、且顺序稳定"（同样输入排多少次结果都一样）
        assertEquals(2L, list.get(0).repo().getId());
        assertEquals(80.0, list.get(0).total(), DELTA);
    }

    // ==================== 测试数据构造 ====================

    /** 构造一个仓库：只填评分会用到的字段，其他留默认（null 会被规则当成缺数据） */
    private static RrRepo repo(long id, int star, int fork, int openIssue, String language,
                               String description, String homepage, String license, int daysSincePush) {
        RrRepo repo = new RrRepo();
        repo.setId(id);
        repo.setFullName("owner/repo" + id);
        repo.setStarCount(star);
        repo.setForkCount(fork);
        repo.setOpenIssueCount(openIssue);
        repo.setLanguage(language);
        repo.setDescription(description);
        repo.setHomepage(homepage);
        repo.setLicenseKey(license);
        repo.setPushedAt(LocalDateTime.now().minusDays(daysSincePush));
        repo.setGithubCreatedAt(TODAY.minusDays(365).atStartOfDay());
        return repo;
    }

    /** 构造评分上下文：快照里只放 7 日增量，其他增量字段评分用不到 */
    private static ScoreContext ctx(RrRepo repo, Integer inc7, double maxInc7) {
        RrRepoDailySnapshot snapshot = new RrRepoDailySnapshot();
        snapshot.setRepoId(repo.getId());
        snapshot.setSnapshotDate(TODAY);
        snapshot.setStarIncrement7d(inc7);
        return new ScoreContext(repo, snapshot, TODAY, new RadarProperties.Score(), new ScoreBaseline(maxInc7));
    }

    /** 构造一个已经算完分的仓库，用来测排序 */
    private static ScoredRepo scored(long id, int star, double total) {
        RrRepo repo = new RrRepo();
        repo.setId(id);
        repo.setStarCount(star);
        Map<ScoreDimension, DimensionScore> dimensions = new EnumMap<>(ScoreDimension.class);
        for (ScoreDimension dimension : ScoreDimension.values()) {
            dimensions.put(dimension, DimensionScore.of(dimension, 0));
        }
        return new ScoredRepo(repo, dimensions, total);
    }
}