package com.reporadar.modules.issuecase.entity;

import com.mybatisflex.annotation.Id;
import com.mybatisflex.annotation.KeyType;
import com.mybatisflex.annotation.Table;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 提交记录（rr_commit）。
 * <p>
 * 只取默认分支的最近 N 条。作用是给案例补一条"修复提交"证据：
 * PR 被 squash 合并后，diff 不在 PR 里而在合并提交里，提交信息往往也写着修的是什么。
 * 唯一键 (repo_id, commit_sha)：同一仓库同一 SHA 只存一条，跨仓库允许同 SHA（fork 关系）。
 */
@Data
@Table("rr_commit")
public class RrCommit {

    @Id(keyType = KeyType.Auto)
    private Long id;

    private Long repoId;

    private String commitSha;

    /** 完整提交信息（含标题和正文） */
    private String message;

    private String authorName;

    private String authorEmail;

    private LocalDateTime committedAt;

    /** 第一个父提交 SHA。存它是为了将来能画出提交链，M5 阶段不用 */
    private String parentSha;

    private String rawPayload;

    private LocalDateTime createTime;
}