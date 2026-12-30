package com.reporadar.modules.score.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * 一次评分的汇总结果（POST /api/score/run 的返回）。
 * <p>
 * 为什么要把 weights 和 top 一起返回：
 * ① weights 是本轮生效的权重——验收里"公式可配置"这条，看返回值就能证明配置真的生效了，
 *    不用再去 yml 里翻；
 * ② top 是入选名单的摘要，手工触发一次之后能直接看到结果，不用再调一次 ranking 接口。
 */
@Data
@Schema(description = "评分汇总结果")
public class ScoreResultVO {

    @Schema(description = "评分日期")
    private LocalDate date;

    @Schema(description = "参与评分的候选数（清洗通过的条数）")
    private int candidateCount;

    @Schema(description = "入选数量")
    private int selectedCount;

    @Schema(description = "规则版本")
    private String ruleVersion;

    @Schema(description = "本轮生效的权重")
    private Map<String, Double> weights;

    @Schema(description = "入选名单摘要，格式 owner/repo(总分)")
    private List<String> top;

    @Schema(description = "耗时毫秒")
    private long costMs;
}