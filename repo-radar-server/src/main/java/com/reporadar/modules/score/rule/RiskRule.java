package com.reporadar.modules.score.rule;

import com.reporadar.modules.score.enums.ScoreDimension;
import com.reporadar.modules.score.rule.ScoreRule;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 风险扣分：需要冷静看待的地方。
 * <p>
 * 注意这个维度和前三个不一样——它给出的是"扣多少分"，不是"得多少分"。
 * 所以 value 的语义是 penalty：
 *   总分 = 热度×0.40 + 健康×0.25 + 学习×0.35 − 风险扣分
 * <p>
 * 为什么只扣分、还封顶，不做一票否决：
 * 真正该一票否决的（无 License、停更半年、空壳、机器人）在 M2 清洗里已经剔掉了，
 * 到这一步的 47 条都是"能看"的。M3 的风险只负责"同样是能看的，谁更值得先看"，
 * 扣分太多会让排序退化成"谁都没法看"，反而丢失信息。
 */
@Component
public class RiskRule implements ScoreRule {

    /** 停更 90~180 天：温和扣分。超过 180 天的在 M2 就已经被 STALE 剔除了，这档只是兜底 */
    private static final double STALE_MILD = 10;

    /** 停更超过 180 天（理论上不该出现）：扣得更狠一点，但不至于打死 */
    private static final double STALE_SEVERE = 20;

    /** 无 License：M2 已经一票否决，这里再兜一层，防止清洗规则被改窄后漏进来 */
    private static final double NO_LICENSE = 30;

    /** fork/star 超过 50%：典型的 fork 农场/镜像仓，star 数不可信 */
    private static final double FORK_FARM = 10;

    /** Issue/star 超过 30%：不是"活跃"，是"没人处理堆积" */
    private static final double ISSUE_FLOOD = 5;

    /** 7 日增量超过现有 star 的一半：一天涨一半，刷星嫌疑 */
    private static final double STAR_SPIKE = 10;

    @Override
    public ScoreDimension dimension() {
        return ScoreDimension.RISK;
    }

    @Override
    public int order() {
        // 放在最后：虽然四个维度互不依赖，但风险是"减项"，日志里排在最后读起来顺
        return 40;
    }

    @Override
    public DimensionScore evaluate(ScoreContext ctx) {
        List<String> reasons = new ArrayList<>();
        double penalty = 0;

        long days = ctx.daysSincePush();
        if (days > 180) {
            penalty += STALE_SEVERE;
            reasons.add("超过 180 天没推送（-20）");
        } else if (days > 90) {
            penalty += STALE_MILD;
            reasons.add("超过 90 天没推送（-10）");
        }

        String license = ctx.repo().getLicenseKey();
        if (license == null || license.isBlank()) {
            penalty += NO_LICENSE;
            reasons.add("没有开源许可证，代码不可复用（-30）");
        }

        int star = ctx.repo().getStarCount() == null ? 0 : ctx.repo().getStarCount();
        int fork = ctx.repo().getForkCount() == null ? 0 : ctx.repo().getForkCount();
        int openIssue = ctx.repo().getOpenIssueCount() == null ? 0 : ctx.repo().getOpenIssueCount();

        if (star > 0 && (double) fork / star > 0.5) {
            penalty += FORK_FARM;
            reasons.add(String.format("fork/star = %.0f%%，疑似 fork 农场（-10）", fork * 100.0 / star));
        }

        if (star > 0 && (double) openIssue / star > 0.3) {
            penalty += ISSUE_FLOOD;
            reasons.add(String.format("Issue 占 star 的 %.0f%%，维护跟不上（-5）", openIssue * 100.0 / star));
        }

        int inc7 = ctx.starIncrement7d();
        // 分母必须是"7 天前的 star 数"，不能是"现在的 star 数"：
        // 建仓不满 7 天的新仓库，增量天然就等于它的全部 star（每一颗都在窗口内涨的），
        // 拿现在总量当分母会把这批最该上榜的新人一律判成"刷星 -10"。
        // 7 天前星数 = 现在 - 增量；结果为 0 说明它 7 天前还不存在，没有可比基线，直接不判。
        int starBefore = star - Math.max(0, inc7);
        // 同时要求 inc7 > 0：否则 0 > 0 这种边界会把"没涨"当成"暴涨"
        if (inc7 > 0 && starBefore > 0 && inc7 > starBefore * 0.5) {
            penalty += STAR_SPIKE;
            reasons.add(String.format("7 日涨了 %d star，相当于 7 天前总量（%d）的 %.0f%%，涨幅异常（-10）",
                    inc7, starBefore, inc7 * 100.0 / starBefore));
        }

        // 封顶：几条叠起来能到 75 分，不封顶会把好项目直接压成负分，排序失去意义
        double cap = ctx.cfg().getMaxRiskPenalty();
        double value = Math.min(cap, penalty);

        if (reasons.isEmpty()) {
            reasons.add("未触发任何风险项（0）");
        } else {
            reasons.add(String.format("合计 -%d，按上限 -%d 封顶", Math.round(penalty), Math.round(cap)));
        }

        return DimensionScore.of(ScoreDimension.RISK, value, reasons);
    }
}