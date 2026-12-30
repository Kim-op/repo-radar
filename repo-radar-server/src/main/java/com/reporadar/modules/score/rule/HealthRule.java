package com.reporadar.modules.score.rule;

import com.reporadar.modules.score.enums.ScoreDimension;
import com.reporadar.modules.score.rule.ScoreRule;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 健康分：这个项目还能不能持续维护。
 * <p>
 * 三个信号：
 * ① 最近推送距今多少天（占 50%）——最硬的指标，停更的项目读它等于读死代码；
 * ② Issue 堆积比 = open_issue / star（占 35%）——反映"有人在用但没人管"；
 * ③ 仓库年龄（占 15%）——太新的项目接口天天变，读它的成本高。
 * <p>
 * 为什么用固定分档而不是归一化：健康和热度不一样，
 * "3 天没推送"和"300 天没推送"在任何一天、任何候选集里的含义都一样，
 * 用绝对分档跨天可比，也能解释（停更 90 天就是 50 分，不用看别人多少分）。
 */
@Component
public class HealthRule implements ScoreRule {

    /** 活跃度权重 0.5：能不能维护，第一眼看还在不在动 */
    private static final double FRESH_WEIGHT = 0.5;

    /** Issue 堆积权重 0.35 */
    private static final double ISSUE_WEIGHT = 0.35;

    /** 仓库年龄权重 0.15 */
    private static final double AGE_WEIGHT = 0.15;

    /** Issue/star 比例每超 1 个百分点扣 3 分，最多扣 60 分（比例 20% 时见底） */
    private static final double ISSUE_PENALTY_PER_RATIO = 300;

    @Override
    public ScoreDimension dimension() {
        return ScoreDimension.HEALTH;
    }

    @Override
    public int order() {
        return 20;
    }

    @Override
    public DimensionScore evaluate(ScoreContext ctx) {
        List<String> reasons = new ArrayList<>();

        double fresh = freshnessScore(ctx, reasons);
        double issueLoad = issueLoadScore(ctx, reasons);
        double age = ageScore(ctx, reasons);

        double value = fresh * FRESH_WEIGHT + issueLoad * ISSUE_WEIGHT + age * AGE_WEIGHT;
        return DimensionScore.of(ScoreDimension.HEALTH, value, reasons);
    }

    /**
     * 活跃度分档。
     * 分档点选 3/14/30/90/180 天，对应"当天还在改""这个迭代周期内""上个月""上个季度""去年"，
     * 是维护者视角能理解的粒度，不是随便拍的数。
     */
    private double freshnessScore(ScoreContext ctx, List<String> reasons) {
        long days = ctx.daysSincePush();

        double score;
        String label;
        if (days == Long.MAX_VALUE) {
            // pushedAt 为空：数据不完整，落到最差档而不是最好档，脏数据不该被当成活跃
            score = 10;
            label = "推送时间缺失";
        } else if (days <= 3) {
            score = 100;
            label = "3 天内推送过";
        } else if (days <= 14) {
            score = 85;
            label = "2 周内推送过";
        } else if (days <= 30) {
            score = 70;
            label = "1 个月内推送过";
        } else if (days <= 90) {
            score = 50;
            label = "3 个月内推送过";
        } else if (days <= 180) {
            score = 30;
            label = "半年内推送过";
        } else {
            score = 10;
            label = "超过半年没推送";
        }

        reasons.add(String.format("最近推送 %d 天前（%s），活跃度 %d 分",
                days == Long.MAX_VALUE ? -1 : days, label, Math.round(score)));
        return score;
    }

    /** Issue 堆积分：用 open_issue/star 而不是绝对数量，避免大项目天然吃亏 */
    private double issueLoadScore(ScoreContext ctx, List<String> reasons) {
        int star = ctx.repo().getStarCount() == null ? 0 : ctx.repo().getStarCount();
        int openIssue = ctx.repo().getOpenIssueCount() == null ? 0 : ctx.repo().getOpenIssueCount();

        // star 为 0 时比值无意义，按最差的情况给 40 分（100 - 60 上限）
        double ratio = star <= 0 ? 1.0 : (double) openIssue / star;

        double score = 100 - Math.min(60, ratio * ISSUE_PENALTY_PER_RATIO);

        reasons.add(String.format("未关 Issue %d 个，占 star 的 %.2f%%，堆积分 %d 分",
                openIssue, ratio * 100, Math.round(score)));
        return score;
    }

    /** 年龄分：太新的项目接口不稳，读它的时间投入随时会白费 */
    private double ageScore(ScoreContext ctx, List<String> reasons) {
        long age = ctx.daysSinceCreate();

        double score;
        String label;
        if (age < 30) {
            score = 70;
            label = "不足 1 个月，接口还在大改";
        } else if (age < 60) {
            score = 85;
            label = "1~2 个月，趋于稳定";
        } else {
            score = 100;
            label = "超过 2 个月，结构基本定型";
        }

        reasons.add(String.format("仓库已存在 %d 天（%s），年龄分 %d 分", age, label, Math.round(score)));
        return score;
    }
}