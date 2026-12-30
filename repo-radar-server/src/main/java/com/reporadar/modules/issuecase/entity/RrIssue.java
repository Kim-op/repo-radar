package com.reporadar.modules.issuecase.entity;

import com.mybatisflex.annotation.Id;
import com.mybatisflex.annotation.KeyType;
import com.mybatisflex.annotation.Table;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 仓库 Issue（rr_issue）。
 * <p>
 * 表在 V1 里就建好（第 6 张表），M5 第一次往里写。
 * 两个唯一键各管一件事：uk_github_issue_id 防跨仓库重复入库，
 * uk_repo_issue_number 保证"同一仓库的 #123 只有一条"——后者是排障案例引用的口径，
 * 因为人看的是 #123，不是 GitHub 的长 ID。
 */
@Data
@Table("rr_issue")
public class RrIssue {

    @Id(keyType = KeyType.Auto)
    private Long id;

    /** 对应 rr_repo.id */
    private Long repoId;

    private Long githubIssueId;

    /** Issue 编号，就是 URL 末尾那个 #123 */
    private Integer issueNumber;

    private String title;

    private String bodyText;

    /** OPEN / CLOSED */
    private String state;

    /** 关闭原因：COMPLETED / NOT_PLANNED / null */
    private String stateReason;

    private String authorLogin;

    /** labels 存成 JSON 文本（形如 ["bug","help wanted"]），用 String 接避免多一层类型转换 */
    private String labelsJson;

    /** GitHub 侧评论数，用来判断"有没有人讨论" */
    private Integer commentCount;

    /** Issue 创建时间（GitHub 侧，不是入库时间） */
    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    private LocalDateTime closedAt;

    /** 原始 JSON，排查"字段解析错"时能回看原始返回 */
    private String rawPayload;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}