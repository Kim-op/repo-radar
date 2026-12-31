package com.reporadar.modules.shelf.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 置顶/取消置顶请求。
 * <p>
 * 用显式的 pinned 布尔值，而不是"调一次就翻转"：翻转式接口在弱网下最容易出事——
 * 请求超时后用户再点一次，就变成"本来想置顶，结果取消了"。显式目标状态是幂等的。
 */
@Data
@Schema(description = "书架置顶请求")
public class ShelfPinRequestVO {

    @Schema(description = "仓库主键", example = "7")
    private Long repoId;

    @Schema(description = "true 置顶 / false 取消置顶", example = "true")
    private boolean pinned;
}
