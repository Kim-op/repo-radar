package com.reporadar.modules.shelf.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;

/**
 * 书架上的一张卡。
 * <p>
 * 它和首页项目卡不是同一个东西：首页卡讲"这个项目是什么"，书架卡讲"我什么时候把它丢进来的、
 * 它现在还在不在更新"。所以除了仓库基本信息，还带标记日期、卡片标题和置顶标记。
 */
@Data
@Schema(description = "书架条目")
public class ShelfItemVO {

    @Schema(description = "仓库主键", example = "7")
    private Long repoId;

    @Schema(description = "owner/name", example = "LewisOrton/tailremote")
    private String repoFullName;

    @Schema(description = "仓库简介，直接存原文，前端不截断")
    private String description;

    @Schema(description = "主语言", example = "C")
    private String language;

    @Schema(description = "当前星标数", example = "20491")
    private Integer starCount;

    @Schema(description = "主标记类型（分类归属用）：READ / FAVORITE / READ_LATER / NOT_INTERESTED")
    private String feedbackType;

    /**
     * 这个仓库身上的全部标记，按「收藏 → 稍后读 → 读过」的产品顺序。
     * <p>
     * 书架一行 = 一个仓库，不是一行一个标记：同一个项目可以既收藏又读过，
     * 那就一条卡片上挂两个小标签，而不是在列表里出现两遍。
     */
    @Schema(description = "全部标记类型，按产品顺序", example = "[\"FAVORITE\",\"READ\"]")
    private java.util.List<String> types;

    @Schema(description = "标记日期", example = "2026-12-31")
    private LocalDate feedbackDate;

    @Schema(description = "对应的项目卡 id，可能为空（标记时还没有卡）")
    private Long articleId;

    @Schema(description = "项目卡标题，为空时前端显示仓库名 + 提示")
    private String articleTitle;

    @Schema(description = "是否置顶")
    private boolean pinned;

    @Schema(description = "这条标记是不是系统自动判定的（目前只有「读过」会为 true）")
    private boolean autoMarked;
}
