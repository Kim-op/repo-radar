package com.reporadar.modules.collect.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;

/**
 * 候选仓库视图。
 * <p>
 * 为什么不直接返回 RrRepoCandidate 实体：那个对象只有 repo_id，
 * 前端还拿不到项目名和 Star；界面要什么就返回什么，不要暴露整张表。
 */
@Data
@Schema(description = "候选仓库")
public class CandidateVO {

    @Schema(description = "候选记录 ID")
    private Long id;

    @Schema(description = "仓库 ID")
    private Long repoId;

    @Schema(description = "候选日期")
    private LocalDate candidateDate;

    @Schema(description = "来源类型：TRENDING/SEARCH/MANUAL")
    private String sourceType;

    @Schema(description = "来源列表中的名次")
    private Integer sourceRank;

    @Schema(description = "命中的搜索语句")
    private String sourceKeyword;

    @Schema(description = "owner/repo")
    private String fullName;

    @Schema(description = "仓库地址")
    private String htmlUrl;

    @Schema(description = "主要语言")
    private String language;

    @Schema(description = "仓库描述")
    private String description;

    @Schema(description = "Star 数")
    private Integer starCount;

    @Schema(description = "Fork 数")
    private Integer forkCount;
}