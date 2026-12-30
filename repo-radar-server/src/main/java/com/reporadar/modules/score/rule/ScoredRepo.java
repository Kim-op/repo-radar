package com.reporadar.modules.score.rule;

import com.reporadar.modules.collect.entity.RrRepo;
import com.reporadar.modules.score.enums.ScoreDimension;

import java.util.Map;

/**
 * 一个仓库走完全部规则后的完整评分结果：仓库 + 四个维度明细 + 总分。
 * <p>
 * 为什么单独抽一个 record 而不是在 service 里用 Map 传：
 * 排序、落库、返回接口都要用它，用强类型能避免"取错 key"这种低级错误；
 * 而且 record 的 equals/hashCode 是现成的，单测里断言排名时能直接比。
 */
public record ScoredRepo(RrRepo repo, Map<ScoreDimension, DimensionScore> dimensions, double total) {

    /** 取某个维度的结果。键一定存在（四个维度规则齐全），取不到直接 NPE 比返回 null 更早暴露配置问题 */
    public DimensionScore dimension(ScoreDimension dimension) {
        return dimensions.get(dimension);
    }
}