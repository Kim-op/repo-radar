package com.reporadar.modules.issuecase.entity;

import com.mybatisflex.annotation.Id;
import com.mybatisflex.annotation.KeyType;
import com.mybatisflex.annotation.Table;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * Issue 与 PR 的关系（rr_issue_pr_link）。
 * <p>
 * 为什么这张表单独存在：Issue 和 PR 是多对多的（一个 PR 可能一次修三个 Issue，
 * 一个 Issue 也可能被两三个 PR 接力修）。案例表里只能挂一个主 PR，
 * 完整的关系得靠这张表存。
 * <p>
 * link_type 回答"怎么发现的"，confidence_level 回答"这条关系有多可信"——
 * 两个维度分开，是因为"PR 正文写了 fixes #12"和"PR 时间上挨着、模块也一样"
 * 完全是两种证据强度，混成一个字段就没法筛选了。
 */
@Data
@Table("rr_issue_pr_link")
public class RrIssuePrLink {

    @Id(keyType = KeyType.Auto)
    private Long id;

    /** 对应 rr_issue.id */
    private Long issueId;

    /** 对应 rr_pull_request.id */
    private Long prId;

    /** REFERENCE（正文提到编号）/ KEYWORD（fixes、closes 等修复词 + 编号）/ TIME_MODULE（时间接近且模块相同）/ MANUAL */
    private String linkType;

    /** STRONG / MEDIUM / WEAK / NONE */
    private String confidenceLevel;

    /** 关系证据原文，例如 "This fixes #123 by switching to async mode." */
    private String evidenceText;

    private LocalDateTime createTime;
}