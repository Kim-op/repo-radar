package com.reporadar.modules.admin.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 后台刊期明细里的一个项目行（M8）。
 * <p>
 * 只够"判断能不能通过"用：仓库名、卡片标题、阅读深度、审核状态、驳回原因。
 * 卡片的完整正文不在这里——审核真要读全文时点"预览"走 M6 的详情页。
 */
@Data
@Schema(description = "后台刊期项目行")
public class AdminItemVO {

    @Schema(description = "刊期项目 ID（rr_daily_issue_item.id）")
    private Long itemId;

    @Schema(description = "展示顺序")
    private Integer itemOrder;

    @Schema(description = "仓库 ID")
    private Long repoId;

    @Schema(description = "owner/repo")
    private String repoFullName;

    @Schema(description = "卡片 ID，没有卡片时为 null")
    private Long articleId;

    @Schema(description = "卡片标题")
    private String articleTitle;

    @Schema(description = "阅读深度原始值")
    private String learningLevel;

    @Schema(description = "审核状态：PENDING / APPROVED / REJECTED")
    private String reviewStatus;

    @Schema(description = "驳回原因")
    private String rejectReason;
}