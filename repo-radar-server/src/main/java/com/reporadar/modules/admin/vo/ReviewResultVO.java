package com.reporadar.modules.admin.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 单卡审核结果（M8）。
 * <p>
 * 只回三样：审的是哪张、审成了什么、驳回原因是啥。
 * 不回整张卡——审核完前端要的是"这一行状态变了"，不是重新渲染整页。
 */
@Data
@Schema(description = "单卡审核结果")
public class ReviewResultVO {

    @Schema(description = "卡片 ID")
    private Long articleId;

    @Schema(description = "审核后的状态：APPROVED / REJECTED")
    private String reviewStatus;

    @Schema(description = "驳回原因，通过时为 null")
    private String rejectReason;
}