package com.reporadar.modules.issuecase.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;
import java.util.Map;

/**
 * 一次排障采集的结果摘要。
 * <p>
 * 字段全是"验收时要一眼看到"的数字：拉了多少 Issue/PR/Commit、成了几个案例、
 * 各证据档位分别是几条。没有这些数字，跑完只能说"成功了"，没法判断质量。
 */
@Data
@Schema(description = "排障分析执行结果")
public class FetchResultVO {

    private LocalDate date;

    @Schema(description = "参与分析的仓库数（当日入选数）")
    private Integer repoCount;

    @Schema(description = "入库 Issue 数（不含 PR）")
    private Integer issueCount;

    @Schema(description = "入库评论数")
    private Integer commentCount;

    @Schema(description = "入库 PR 数")
    private Integer prCount;

    @Schema(description = "入库 Commit 数")
    private Integer commitCount;

    @Schema(description = "新建立/更新的案例数")
    private Integer caseCount;

    @Schema(description = "证据条数")
    private Integer evidenceCount;

    @Schema(description = "各证据等级分布，如 {STRONG=4, MEDIUM=9}")
    private Map<String, Integer> levelDistribution;

    @Schema(description = "各修复状态分布，如 {CONFIRMED=6, INSUFFICIENT=11}")
    private Map<String, Integer> statusDistribution;

    @Schema(description = "每仓库案例数，如 {owner/repo=3}")
    private Map<String, Integer> casePerRepo;

    @Schema(description = "规则版本")
    private String ruleVersion;

    private Long costMs;
}