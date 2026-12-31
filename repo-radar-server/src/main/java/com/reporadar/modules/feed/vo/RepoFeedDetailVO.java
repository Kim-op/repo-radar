package com.reporadar.modules.feed.vo;

import com.reporadar.modules.issuecase.vo.CaseVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 项目详情 VO（点进卡片后看到的那一页）。
 * <p>
 * 为什么直接复用 M5 的 CaseVO 而不是再定义一套"案例展示 VO"：
 * 案例的字段口径（证据等级、修复状态、证据列表）只有一份定义才不会漂移——
 * M5 改了字段、M6 页面跟着变，比"两个模块各自抄一份字段"可靠得多。
 */
@Data
@Schema(description = "项目详情")
public class RepoFeedDetailVO {

    @Schema(description = "仓库 ID")
    private Long repoId;

    @Schema(description = "owner/repo")
    private String repoFullName;

    @Schema(description = "GitHub 地址，前端右上角跳转用")
    private String repoHtmlUrl;

    @Schema(description = "仓库描述（GitHub 原文）")
    private String description;

    @Schema(description = "主语言")
    private String language;

    @Schema(description = "License 标识，如 mit / apache-2.0")
    private String licenseKey;

    @Schema(description = "星数")
    private Integer starCount;

    @Schema(description = "星标趋势（按日期升序，最多最近 30 个快照点）；不足 2 个点时前端不画线")
    private List<StarPointVO> starTrend;

    @Schema(description = "最近一次快照的 7 日增量，没有历史快照时为 0")
    private Integer starIncrement7d;

    @Schema(description = "Fork 数")
    private Integer forkCount;

    @Schema(description = "开放 Issue 数")
    private Integer openIssueCount;

    @Schema(description = "最后一次 push 时间，用来判断项目是否还在维护")
    private LocalDateTime pushedAt;

    @Schema(description = "当期评分日期")
    private LocalDate scoreDate;

    @Schema(description = "当期总分，缺评分时为 null")
    private BigDecimal totalScore;

    @Schema(description = "当期是否入选（1 入选）")
    private Integer selected;

    @Schema(description = "当期项目卡；该仓库当期没有卡片时为 null，前端显示“本期暂无观察卡”")
    private FeedItemVO article;

    @Schema(description = "该仓库的排障案例（证据来源），按证据强度排序")
    private List<CaseVO> cases;
}