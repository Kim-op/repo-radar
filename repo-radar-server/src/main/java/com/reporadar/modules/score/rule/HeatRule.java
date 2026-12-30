package com.reporadar.modules.score.rule;

import com.reporadar.modules.score.enums.ScoreDimension;
import com.reporadar.modules.score.rule.ScoreRule;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 热度分：这个项目是不是真的在涨。
 * <p>
 * 由两件事合成：
 * ① 7 日 star 增量（占 80%）——主信号，直接反映"最近有没有人抢着要"；
 * ② fork/star 比例（占 20%）——辅助信号，判断这个热度是"收藏愿望"还是"真的有人拿去用"。
 * <p>
 * 为什么增量要用对数归一化，而不是直接按比例：
 * GitHub 的 star 分布是典型的长尾（今天数据里最高 16785、平均 2285、一半是 0），
 * 线性归一化会让第一名 100 分、第二名 17 分，其余全挤在 0~10，
 * 排序变成"第一名和其他人"，中间的区分度全浪费了。对数压缩后第一 100、第二 82，梯度才够用。
 */
@Component
public class HeatRule implements ScoreRule {

    /** 增量权重 0.8：热度这件事主要由"涨多少"决定，fork 只能微调 */
    private static final double GROWTH_WEIGHT = 0.8;

    /** fork/star 比例权重 0.2 */
    private static final double SPREAD_WEIGHT = 0.2;

    /** 比例下界：低于 5% 说明几乎没人 fork，可能只是被收藏的工具/清单 */
    private static final double SPREAD_LOW = 0.05;

    /** 比例上界：高于 30% 已经很接近 fork 农场（大量 fork 不 star 的镜像仓） */
    private static final double SPREAD_HIGH = 0.30;

    @Override
    public ScoreDimension dimension() {
        return ScoreDimension.HEAT;
    }

    @Override
    public int order() {
        return 10;
    }

    @Override
    public DimensionScore evaluate(ScoreContext ctx) {
        // reasons 逐条攒下来，最后整包写进 score_detail，接口和库里都能看到"为什么是这个分"
        List<String> reasons = new ArrayList<>();

        double growth = growthScore(ctx, reasons);
        double spread = spreadScore(ctx, reasons);

        double value = growth * GROWTH_WEIGHT + spread * SPREAD_WEIGHT;
        return DimensionScore.of(ScoreDimension.HEAT, value, reasons);
    }

    /** 7 日增量的对数归一化分：当日最高的那个仓库拿 100 分 */
    private double growthScore(ScoreContext ctx, List<String> reasons) {
        int inc7 = ctx.starIncrement7d();
        double max = ctx.baseline().maxStarIncrement7d();

        // 当日一条增量数据都没有（比如第一次跑、快照还没生成），归一化分母是 0，
        // 除法会得到 NaN/Infinity，直接返回 0 比修 bug 现场好看，也让排序有确定性
        if (max <= 0) {
            reasons.add("当日没有可用的 7 日增量，增量部分按 0 分计");
            return 0;
        }

        // log1p(x) = ln(1+x)，x=0 时为 0，正好保证"零增长 = 0 分"，不用另外判零
        double score = 100 * Math.log1p(inc7) / Math.log1p(max);

        reasons.add(String.format("7 日新增 %d star，当日最高 %d，对数归一化得 %d 分",
                inc7, (long) max, Math.round(score)));
        return score;
    }

    /** fork/star 比例分：落在 5%~30% 的成熟区间给满分，两端线性衰减 */
    private double spreadScore(ScoreContext ctx, List<String> reasons) {
        int star = ctx.repo().getStarCount() == null ? 0 : ctx.repo().getStarCount();
        int fork = ctx.repo().getForkCount() == null ? 0 : ctx.repo().getForkCount();

        // star 为 0 时算不出比例，按 0 处理（M2 已经把 1000 star 以下的滤掉了，这里只是防御）
        double ratio = star <= 0 ? 0 : Math.min(1.0, (double) fork / star);

        double score;
        if (ratio < SPREAD_LOW) {
            // 下界以下：线性给 60~100 分。不给 0 分是因为"没人 fork"只是弱信号，不该把热度直接打死
            score = 60 + ratio / SPREAD_LOW * 40;
        } else if (ratio <= SPREAD_HIGH) {
            // 成熟区间：满分
            score = 100;
        } else {
            // 上界以上：每超 1 个百分点扣 2 分，最低到 0（fork 农场特征）
            score = Math.max(0, 100 - (ratio - SPREAD_HIGH) * 200);
        }

        reasons.add(String.format("fork/star = %.1f%%，%s", ratio * 100,
                ratio < SPREAD_LOW ? "偏低（收藏型项目）"
                        : ratio <= SPREAD_HIGH ? "落在 5%~30% 的健康区间"
                        : "偏高（疑似 fork 农场）"));
        return score;
    }
}