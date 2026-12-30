package com.reporadar.modules.score.rule;

import com.reporadar.modules.score.enums.ScoreDimension;

import java.util.List;

/**
 * 单个维度的打分结果：分数 + 为什么得这个分的若干条依据。
 * <p>
 * 为什么用 record 而不是普通类：它只是一次计算的输出，出了方法就没人改它，
 * 不需要 setter、不需要继承，record 天生不可变，省掉一堆样板代码。
 * <p>
 * 为什么要把 reasons 一起带出来：落库时写进 score_detail 的 JSON，
 * 半年后回头看"当时为什么给这仓库 72 分热度"，不用重新跑一遍算。
 */
public record DimensionScore(ScoreDimension dimension, double value, List<String> reasons) {

    /**
     * 统一出口：把分数裁到 0~100。
     * <p>
     * 各规则内部算法不同，可能算出负数（比如扣分相减）或超过 100（比如加权叠加上限写大了）。
     * 与其在每条规则里各写一次 clamp，不如在唯一的构造入口收口一次，
     * 保证外面拿到的 value 永远在合法区间，后面算总分时不用再防一遍。
     */
    public static DimensionScore of(ScoreDimension dimension, double value, List<String> reasons) {
        double clamped = Math.max(0, Math.min(100, value));
        return new DimensionScore(dimension, clamped, reasons);
    }

    /** 便捷写法：依据不多时直接传可变参数，省掉外面包一层 List.of */
    public static DimensionScore of(ScoreDimension dimension, double value, String... reasons) {
        return of(dimension, value, List.of(reasons));
    }
}