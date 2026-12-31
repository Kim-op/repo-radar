package com.reporadar.modules.shelf.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 书架的一栏（一个标记类型）。
 * <p>
 * 分栏而不是一个长列表：四个标记的用途完全不同——收藏是"我认这个项目"，
 * 稍后读是"还没看"，读过是"看完了"，不感兴趣是"别再推给我"。混在一起就没法用了。
 */
@Data
@Schema(description = "书架分栏")
public class ShelfGroupVO {

    @Schema(description = "标记类型", example = "FAVORITE")
    private String type;

    @Schema(description = "这一栏的中文名", example = "收藏")
    private String label;

    @Schema(description = "这一栏的条数")
    private int count;

    @Schema(description = "条目，置顶在前、其余按标记时间倒序")
    private List<ShelfItemVO> items = new ArrayList<>();
}
