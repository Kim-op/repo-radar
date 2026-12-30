package com.reporadar.modules.score.rule;

import com.reporadar.modules.score.enums.ScoreDimension;


/**
 * 一条评分规则：负责一个维度的打分。
 * <p>
 * 和 M2 的 CleanRule 长得像，但语义不同：
 * CleanRule 是"判定"——命中即拒，短路，只出一条结论；
 * ScoreRule 是"计算"——每个维度都要算，四份结果全部保留，最后加权合成总分。
 * 所以这里没有 pass/fail，只有 value，也没有短路（四个维度缺一个总分就不完整）。
 * <p>
 * 为什么用接口 + 多个 @Component，而不是在一个类里写四个 if：
 * 加维度、改维度、单独测某个维度都不用动其他代码；
 * 而且每个维度的判档参数和注释都待在自己文件里，读起来不串味。
 */
public interface ScoreRule {

    /** 这条规则负责哪个维度。四个维度各一条规则，一一对应，不允许两条规则抢同一个维度 */
    ScoreDimension dimension();

    /**
     * 执行顺序。
     * <p>
     * Spring 注入 List 时不保证顺序，所以和 M2 一样：自己定 order()，在构造器里排一次。
     * 这里顺序不影响结果（四个维度互不依赖），但仍然固定下来——
     * 日志、JSON 明细、单测的断言顺序都依赖它，乱了会让排查变得很难受。
     */
    int order();

    /** 打分。只读 ctx，不查库、不写库、不调外部接口，保证可重放 */
    DimensionScore evaluate(ScoreContext ctx);
}