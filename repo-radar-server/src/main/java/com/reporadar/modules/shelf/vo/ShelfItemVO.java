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

    @Schema(description = "标记类型：READ / FAVORITE / READ_LATER / NOT_INTERESTED")
    private String feedbackType;

    @Schema(description = "标记日期", example = "2026-12-31")
    private LocalDate feedbackDate;

    @Schema(description = "对应的项目卡 id，可能为空（标记时还没有卡）")
    private Long articleId;

    @Schema(description = "项目卡标题，为空时前端显示仓库名 + 提示")
    private String articleTitle;

    @Schema(description = "是否置顶")
    private boolean pinned;
}
