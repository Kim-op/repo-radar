package com.reporadar.modules.score.rule;

import com.reporadar.modules.score.enums.ScoreDimension;
import com.reporadar.modules.score.rule.ScoreRule;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * 学习分：值不值得花时间读。
 * <p>
 * 三个信号：
 * ① 文档完整度（占 45%）——描述长度 + 有没有主页，这是"能不能看懂它在干什么"的门槛；
 * ② 代码规模（占 35%）——star 落在 3k~60k 最适合精读：太小说明没人验证过，太大读不动；
 * ③ 语言可读性（占 20%）——有明确主语言比纯脚本/纯文档集合更值得读。
 * <p>
 * 这里的短板是真实的：M3 还没拉 README（M1 只存了描述），所以"文档完整度"只能拿描述和主页顶。
 * 等后面补了 README 快照场（rr_repo_readme 已经有表），把这一项换成 README 长度/结构，
 * 权重和分档都不用动，只改 docScore 的实现——这也是为什么每个维度单独一个类。
 */
@Component
public class LearningRule implements ScoreRule {

    private static final double DOC_WEIGHT = 0.45;
    private static final double SCALE_WEIGHT = 0.35;
    private static final double READ_WEIGHT = 0.20;

    /** 描述达到这个长度就算"说清楚了"（大约两句话） */
    private static final int DOC_FULL_LENGTH = 80;

    /** 有主页额外加的分：说明作者愿意为项目维护一个正经的说明入口 */
    private static final double HOMEPAGE_BONUS = 30;

    /**
     * 这些语言本身是"胶水/文档"，仓库大多是一堆脚本或清单，
     * 读完能学到的架构设计有限，所以不给满分——不是歧视，是"精读性价比"的口径。
     */
    private static final Set<String> GLUE_LANGUAGES = Set.of(
            "shell", "html", "css", "markdown", "makefile", "dockerfile", "batchfile");

    @Override
    public ScoreDimension dimension() {
        return ScoreDimension.LEARNING;
    }

    @Override
    public int order() {
        return 30;
    }

    @Override
    public DimensionScore evaluate(ScoreContext ctx) {
        List<String> reasons = new ArrayList<>();

        double doc = docScore(ctx, reasons);
        double scale = scaleScore(ctx, reasons);
        double read = readabilityScore(ctx, reasons);

        double value = doc * DOC_WEIGHT + scale * SCALE_WEIGHT + read * READ_WEIGHT;
        return DimensionScore.of(ScoreDimension.LEARNING, value, reasons);
    }

    /** 文档分：描述长度折算 0~70 分，有主页再加 30 分，封顶 100 */
    private double docScore(ScoreContext ctx, List<String> reasons) {
        String desc = ctx.repo().getDescription() == null ? "" : ctx.repo().getDescription().trim();
        int length = desc.length();

        double score = Math.min(100, length * 100.0 / DOC_FULL_LENGTH) * 0.7;

        String homepage = ctx.repo().getHomepage();
        boolean hasHomepage = homepage != null && !homepage.isBlank();
        if (hasHomepage) {
            score += HOMEPAGE_BONUS;
        }
        // 70 + 30 正好 100，不会超，但保留下面的封顶是防止以后调整常数时忘了这一层
        score = Math.min(100, score);

        reasons.add(String.format("描述 %d 字%s，文档分 %d 分",
                length, hasHomepage ? "、有主页" : "、无主页", Math.round(score)));
        return score;
    }

    /** 规模分：star 落在 3k~60k 最适合精读 */
    private double scaleScore(ScoreContext ctx, List<String> reasons) {
        int star = ctx.repo().getStarCount() == null ? 0 : ctx.repo().getStarCount();

        double score;
        String label;
        if (star < 3000) {
            score = 70;
            label = "规模偏小，缺少真实使用验证";
        } else if (star <= 60000) {
            score = 100;
            label = "3k~60k，精读成本最合适";
        } else if (star <= 200000) {
            score = 75;
            label = "规模偏大，通读成本高";
        } else {
            score = 55;
            label = "超大项目，适合按模块挑着读";
        }

        reasons.add(String.format("%d star（%s），规模分 %d 分", star, label, Math.round(score)));
        return score;
    }

    /** 语言可读性：有主语言 100，胶水语言 70，纯文档仓库 50 */
    private double readabilityScore(ScoreContext ctx, List<String> reasons) {
        String language = ctx.repo().getLanguage();

        double score;
        String label;
        if (language == null || language.isBlank()) {
            score = 50;
            label = "没有主语言，多为文档/清单类仓库";
        } else if (GLUE_LANGUAGES.contains(language.toLowerCase())) {
            score = 70;
            label = "以脚本/文档为主，架构可学的不多";
        } else {
            score = 100;
            label = "有明确工程语言";
        }

        reasons.add(String.format("语言 %s（%s），可读性 %d 分",
                language == null || language.isBlank() ? "无" : language, label, Math.round(score)));
        return score;
    }
}