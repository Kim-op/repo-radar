package com.reporadar.modules.issuecase.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 一条证据。
 * <p>
 * 前端点开案例时看到的就是这个结构：类型 → 原文片段 → 点开原帖。
 * quote_text 是写作时从原文截的，不是渲染时再查一次——
 * 原文可能被编辑或删除，引用要保留"当时引的是什么"。
 */
@Data
@Schema(description = "案例证据")
public class EvidenceVO {

    private Long id;
    private Long caseId;

    @Schema(description = "ISSUE / COMMENT / PR / COMMIT / PR_FILE / RELEASE")
    private String evidenceType;

    private Long sourceId;
    private String sourceUrl;
    private String quoteText;
    private Integer evidenceOrder;
}