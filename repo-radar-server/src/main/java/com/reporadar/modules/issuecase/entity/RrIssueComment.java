package com.reporadar.modules.issuecase.entity;

import com.mybatisflex.annotation.Id;
import com.mybatisflex.annotation.KeyType;
import com.mybatisflex.annotation.Table;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * Issue 评论（rr_issue_comment）。
 * <p>
 * 为什么单独一张表而不是塞进 rr_issue：评论是排障案例的"证据行"，
 * 案例要能精确引用"某个人在某条评论里说的那句话"，塞进 JSON 就没法单条引用了。
 * uk_github_comment_id 保证同一评论只入一次（重跑不会翻倍）。
 */
@Data
@Table("rr_issue_comment")
public class RrIssueComment {

    @Id(keyType = KeyType.Auto)
    private Long id;

    /** 对应 rr_issue.id（不是 github_issue_id） */
    private Long issueId;

    private Long githubCommentId;

    private String authorLogin;

    private String commentText;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    private String rawPayload;

    private LocalDateTime createTime;
}