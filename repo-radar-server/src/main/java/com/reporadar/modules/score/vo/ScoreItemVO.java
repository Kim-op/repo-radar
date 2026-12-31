package com.reporadar.modules.score.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * 榜单条目（GET /api/score/ranking 的返回元素）。
 * <p>
 * 字段是 rr_repo_score 和 rr_repo 的拼装视图，只放"列表上要显示"的东西：
 * 分项分数让人能看出"为什么排这个位置"，star 数用来快速判断规模，
 * 明细 JSON 太沉，列表接口不带（要细节去查库或加详情接口）。
 */
@Data
@Schema(description = "评分榜单条目")
public class ScoreItemVO {

    @Schema(description = "名次，从 1 开始")
    private Integer rank;

    @Schema(description = "仓库主键")
    private Long repoId;

    @Schema(description = "owner/repo")
    private String fullName;

    @Schema(description = "主语言")
    private String language;

    @Schema(description = "star 数")
    private Integer starCount;

    @Schema(description = "热度分 0~100")
    private BigDecimal heatScore;

    @Schema(description = "健康分 0~100")
    private BigDecimal healthScore;

    @Schema(description = "学习分 0~100")
    private BigDecimal learningScore;

    @Schema(description = "风险扣分 0~40，是减项")
    private BigDecimal riskPenalty;

    @Schema(description = "总分 0~100")
    private BigDecimal totalScore;

    @Schema(description = "是否入选当日前 N：1 是 / 0 否")
    private Integer selected;

    /**
     * 星标趋势（按日期升序，最多最近 30 天内的快照点）。
     * <p>
     * 榜单行宽了以后，仓库名和分数之间空出一大片，读者在那儿没有东西可看；
     * 这条迷你折线放的就是"这个仓库最近涨得快不快"，和详情页大图同源（同一张快照表）。
     * 点数不足 2 个时前端不画线——一个点连不成趋势，硬画只会是一条看不见的水平线。
     */
    @Schema(description = "星标趋势（按日期升序，最多最近 30 天）；不足 2 个点时前端不画线")
    private List<StarTrendPointVO> starTrend;
}