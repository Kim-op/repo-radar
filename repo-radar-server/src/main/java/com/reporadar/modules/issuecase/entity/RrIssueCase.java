package com.reporadar.modules.issuecase.entity;

import com.mybatisflex.annotation.Id;
import com.mybatisflex.annotation.KeyType;
import com.mybatisflex.annotation.Table;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 排障案例（rr_issue_case）——M5 的最终产物。
 * <p>
 * 一个 Issue 最多出一个案例（uk_issue_case 保证），所以案例是"精选后的结果"，
 * 不是"所有 Issue 的镜像"。哪些 Issue 值得成案，由证据等级和排名决定。
 * <p>
 * writer_model_version / critic_model_version / review_status 三列在 M5 阶段留空或默认：
 * M5 的案例是纯规则生成的，还没有模型参与。这三列是给 M4 准备的，
 * 现在就建好是为了 M4 上线时不用改表结构、不用迁数据。
 */
@Data
@Table("rr_issue_case")
public class RrIssueCase {

    @Id(keyType = KeyType.Auto)
    private Long id;

    private Long repoId;

    private Long issueId;

    /** 主关联 PR，可为空（没有 PR 就是"没修好/自己修好了没说"） */
    private Long prId;

    private String caseTitle;

    /** 问题现象：从 Issue 正文提炼（去掉模板、checklist、大段日志） */
    private String problemSummary;

    /** 根因：优先取已验证的 PR/评论原文，取不到就留空，不要编 */
    private String rootCause;

    /** 修复方式：PR 标题 + 合并提交信息，或评论里的 workaround */
    private String fixSummary;

    /** 涉及模块：来自代码路径片段，取不到就空 */
    private String moduleName;

    /** 问题类型：DEPENDENCY / BUILD / RUNTIME_ERROR / CONFIG / PERFORMANCE / DATA / API / OTHER */
    private String problemType;

    /** CONFIRMED（有已合并修复）/ INFERRED（有证据推断）/ UNRESOLVED（仍开放）/ INSUFFICIENT（未确认） */
    private String fixStatus;

    /** STRONG / MEDIUM / WEAK / NONE，和 fixStatus 是两个维度：证据强 ≠ 结论确定 */
    private String confidenceLevel;

    /** 学习价值：这一条为什么值得读，一句人话 */
    private String learningValue;

    private String writerModelVersion;

    private String criticModelVersion;

    /** PENDING / APPROVED / REJECTED。M5 全部 PENDING，审核是 M8 */
    private String reviewStatus;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}