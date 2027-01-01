package com.reporadar.modules.feedback.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * 某天的反馈概览（M7），后台用。
 * <p>
 * 三个问题：今天有多少反馈？哪类最多？谁被标了不感兴趣？
 */
@Data
@Schema(description = "某天的反馈概览")
public class FeedbackSummaryVO {

    @Schema(description = "统计日期")
    private LocalDate date;

    @Schema(description = "当天反馈总条数")
    private int total;

    @Schema(description = "按类型计数，没有的类型不出现；**只统计手点的**，自动判定不算在内",
            example = "{\"FAVORITE\":2,\"NOT_INTERESTED\":1}")
    private Map<String, Integer> byType;

    @Schema(description = "当天系统自动记下的「读过」条数，与 byType 分开报")
    private int autoRead;

    @Schema(description = "各类型的中文标签，前端直接显示，不用自己映射")
    private Map<String, String> labels;

    @Schema(description = "当天被标记不感兴趣的仓库（含次数）")
    private List<RepoCountVO> notInterested;

    /**
     * 仓库计数行。
     */
    @Data
    @Schema(description = "仓库计数")
    public static class RepoCountVO {
        @Schema(description = "仓库 ID")
        private Long repoId;
        @Schema(description = "owner/repo")
        private String repoFullName;
        @Schema(description = "次数，排除名单里为 null")
        private Integer cnt;
    }
}