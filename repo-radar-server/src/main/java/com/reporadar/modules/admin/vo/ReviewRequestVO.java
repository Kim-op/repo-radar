package com.reporadar.modules.admin.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 单卡审核入参（M8）。
 */
@Data
@Schema(description = "单卡审核入参")
public class ReviewRequestVO {

    @Schema(description = "PASS 通过 / REJECT 驳回", example = "PASS")
    private String decision;

    @Schema(description = "驳回原因，decision=REJECT 时必填", example = "标题像广告语，没有说明解决什么问题")
    private String rejectReason;
}