package com.reporadar.modules.issuecase.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * 案例视图（列表接口返回）。
 * <p>
 * 在表字段之外多给了三类"人要看"的东西：
 * ① 仓库名、Issue 编号、PR 编号——否则前端拿到一堆 ID 没法显示；
 * ② 状态和等级的中文标签——英文枚举给机器看，标签给人看；
 * ③ 证据列表——案例的说服力全在证据上，列表接口直接带上，省一次请求。
 */
@Data
@Schema(description = "排障案例")
public class CaseVO {

    private Long id;
    private Long repoId;
    private String repoFullName;

    private Long issueId;
    private Integer issueNumber;
    private String issueTitle;
    private String issueState;

    private Long prId;
    private Integer prNumber;

    private String caseTitle;
    private String problemSummary;
    private String rootCause;
    private String fixSummary;
    private String moduleName;

    @Schema(description = "问题类型枚举名")
    private String problemType;
    @Schema(description = "问题类型中文")
    private String problemTypeLabel;

    @Schema(description = "修复状态枚举名")
    private String fixStatus;
    @Schema(description = "修复状态中文，UNRESOLVED/INSUFFICIENT 要显眼提示")
    private String fixStatusLabel;

    @Schema(description = "证据等级枚举名")
    private String confidenceLevel;
    private String confidenceLevelLabel;

    private String learningValue;
    private String reviewStatus;

    @Schema(description = "证据条数")
    private Integer evidenceCount;

    private List<EvidenceVO> evidences;
}