package com.reporadar.modules.feed.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * 推文流里的一个项目卡片（列表项）。
 * <p>
 * 只放"列表上要显示"的字段：标题、一句话、难度、耗时、星数、分数、案例数。
 * 正文（problemSolved / rootCause 之类）不放这里——列表 10 条一次拉全正文会让首屏变重，
 * 详情走 /api/feed/repo/{id}。
 */
@Data
@Schema(description = "推文项目卡片")
public class FeedItemVO {

    @Schema(description = "项目卡 ID（rr_repo_article.id）")
    private Long articleId;

    @Schema(description = "刊期项目 ID（rr_daily_issue_item.id）")
    private Long dailyIssueItemId;

    @Schema(description = "展示顺序，从 1 开始")
    private Integer itemOrder;

    @Schema(description = "仓库 ID")
    private Long repoId;

    @Schema(description = "owner/repo")
    private String repoFullName;

    @Schema(description = "GitHub 地址")
    private String repoHtmlUrl;

    @Schema(description = "主语言")
    private String repoLanguage;

    @Schema(description = "星数")
    private Integer starCount;

    @Schema(description = "当日总分，缺评分时为 null")
    private BigDecimal totalScore;

    @Schema(description = "卡片标题")
    private String title;

    @Schema(description = "一句话介绍")
    private String oneLineIntro;

    @Schema(description = "亮点，2~4 条")
    private List<String> highlights;

    /**
     * 速读三条：首页卡片上直接展示，让读者不点开也能判断值不值得读。
     * 为空（老卡）时前端整块不渲染，不留空框。
     */
    @Schema(description = "速读三条：它做什么 / 最值得看的一处 / 上手门槛或已知坑")
    private List<String> quickRead;

    /** QUICK_READ / CAREFUL_READ / SOURCE_READ */
    @Schema(description = "阅读深度原始值", example = "CAREFUL_READ")
    private String learningLevel;

    @Schema(description = "阅读深度中文标签", example = "值得细读")
    private String learningLevelLabel;

    /** JUNIOR / MIDDLE / SENIOR */
    @Schema(description = "适合人群原始值", example = "MIDDLE")
    private String suitableLevel;

    @Schema(description = "适合人群中文标签", example = "中级")
    private String suitableLevelLabel;

    @Schema(description = "预计投入时间，模型给的区间原文")
    private String estimatedTime;

    @Schema(description = "前置知识")
    private String prerequisites;

    @Schema(description = "该仓库的排障案例总数")
    private int caseCount;

    @Schema(description = "其中证据充分（STRONG）的条数")
    private int strongCaseCount;
}