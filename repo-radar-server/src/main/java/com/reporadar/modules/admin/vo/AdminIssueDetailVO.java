package com.reporadar.modules.admin.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 后台刊期明细（M8）：一个刊期 + 它的全部项目行 + 发布前检查结果。
 */
@Data
@Schema(description = "后台刊期明细")
public class AdminIssueDetailVO {

    @Schema(description = "刊期 ID")
    private Long id;

    @Schema(description = "刊期日期")
    private LocalDate issueDate;

    @Schema(description = "标题")
    private String title;

    @Schema(description = "副标题")
    private String subtitle;

    @Schema(description = "发布状态")
    private String publishStatus;

    @Schema(description = "发布时间")
    private LocalDateTime publishedAt;

    @Schema(description = "项目总数")
    private int itemCount;

    @Schema(description = "已通过数")
    private int approvedCount;

    @Schema(description = "待审数")
    private int pendingCount;

    @Schema(description = "驳回数")
    private int rejectedCount;

    /**
     * 现在能不能发布。
     * <p>
     * 把这个判断放在后端算好、前端只读结果，是为了让"为什么不能发"只有一处答案：
     * 前端少写一遍规则，就不会出现"按钮亮着、点了报错"的情况。
     */
    @Schema(description = "当前是否允许发布")
    private boolean publishable;

    @Schema(description = "不允许发布的原因，可发布时为 null")
    private String blockReason;

    @Schema(description = "项目行")
    private List<AdminItemVO> items;
}