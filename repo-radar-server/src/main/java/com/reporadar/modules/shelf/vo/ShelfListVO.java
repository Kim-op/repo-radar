package com.reporadar.modules.shelf.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 书架整页数据。
 * <p>
 * 带上 {@code enabled}：书架是新加的功能，开关关掉时接口不应该 404 或者报错，
 * 而是明确告诉前端"这个功能被关掉了"，前端据此隐藏入口——这样一键回退时不会留下一堆死链接。
 */
@Data
@Schema(description = "我的书架")
public class ShelfListVO {

    @Schema(description = "书架功能是否开启（radar.shelf.enabled）")
    private boolean enabled = true;

    @Schema(description = "四个标记加起来的总数")
    private int total;

    @Schema(description = "分栏，顺序固定：收藏 → 稍后读 → 读过 → 不感兴趣")
    private List<ShelfGroupVO> groups = new ArrayList<>();
}
