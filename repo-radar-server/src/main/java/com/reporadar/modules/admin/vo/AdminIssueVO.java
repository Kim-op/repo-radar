package com.reporadar.modules.admin.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 审核后台的刊期列表行（M8）。
 * <p>
 * 比读者侧的 DailyFeedVO 多三个数字：通过 / 待审 / 驳回。
 * 运营打开后台第一眼要知道的是"这一期能不能发"，而不是"这一期写了什么"。
 */
@Data
@Schema(description = "后台刊期列表行")
public class AdminIssueVO {

    @Schema(description = "刊期 ID")
    private Long id;

    @Schema(description = "刊期日期")
    private LocalDate issueDate;

    @Schema(description = "标题")
    private String title;

    @Schema(description = "发布状态：DRAFT / PUBLISHED")
    private String publishStatus;

    @Schema(description = "发布时间，草稿为 null")
    private LocalDateTime publishedAt;

    @Schema(description = "项目总数")
    private int itemCount;

    @Schema(description = "已通过审核的卡片数")
    private int approvedCount;

    @Schema(description = "待审卡片数")
    private int pendingCount;

    @Schema(description = "被驳回卡片数")
    private int rejectedCount;
}