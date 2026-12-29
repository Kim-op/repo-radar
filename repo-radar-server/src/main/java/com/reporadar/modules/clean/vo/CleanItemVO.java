package com.reporadar.modules.clean.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;

/**
 * 单条清洗结论（列表接口用）。
 * <p>
 * 直接 JOIN 了 rr_repo 的 4 个字段：前端展示"哪些仓库被拒、为什么"时
 * 不用再拿 repoId 回查一次，一次查询解决，少一次往返。
 */
@Data
@Schema(description = "单条清洗结论")
public class CleanItemVO {

    @Schema(description = "清洗结果 ID")
    private Long id;

    @Schema(description = "仓库 ID")
    private Long repoId;

    @Schema(description = "清洗日期")
    private LocalDate cleanDate;

    @Schema(description = "是否通过：1 通过 / 0 拒绝")
    private Integer passed;

    @Schema(description = "拒绝原因编码，通过时为 null")
    private String rejectReason;

    @Schema(description = "拒绝明细")
    private String rejectDetail;

    @Schema(description = "规则版本")
    private String ruleVersion;

    @Schema(description = "owner/repo，来自 rr_repo")
    private String fullName;

    @Schema(description = "仓库所有者")
    private String ownerLogin;

    @Schema(description = "Star 数")
    private Integer starCount;

    @Schema(description = "主要语言")
    private String language;
}