package com.reporadar.modules.issuecase.entity;

import com.mybatisflex.annotation.Id;
import com.mybatisflex.annotation.KeyType;
import com.mybatisflex.annotation.Table;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 案例证据（rr_issue_case_evidence）。
 * <p>
 * 这张表是"不许编"的技术保证：案例里每一句结论，都要能在这里指回一条原文。
 * 所以 evidence_type + source_id + quote_text 三个字段是核心：
 * 类型决定去哪张表找源记录，quote_text 存被引用那段原文（原文改了也能看到当时引的是什么）。
 * <p>
 * 没有唯一键：同一个案例可以引用同一条评论的多个片段，也可以重复引用（展示顺序不同）。
 * 幂等靠"先按 case_id 删干净再整批插"，不用唯一键去纠缠。
 */
@Data
@Table("rr_issue_case_evidence")
public class RrIssueCaseEvidence {

    @Id(keyType = KeyType.Auto)
    private Long id;

    /** 对应 rr_issue_case.id */
    private Long caseId;

    /** ISSUE / COMMENT / PR / COMMIT / PR_FILE / RELEASE */
    private String evidenceType;

    /** 源表主键：ISSUE→rr_issue.id，COMMENT→rr_issue_comment.id，PR→rr_pull_request.id，COMMIT→rr_commit.id */
    private Long sourceId;

    /** 原文链接，前端"查看原帖"直接用 */
    private String sourceUrl;

    /** 引用片段（截断后的原文） */
    private String quoteText;

    /** 展示顺序，从 0 开始：现象→讨论→修复 */
    private Integer evidenceOrder;

    private LocalDateTime createTime;
}