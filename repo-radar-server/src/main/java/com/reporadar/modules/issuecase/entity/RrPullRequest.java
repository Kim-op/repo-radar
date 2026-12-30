package com.reporadar.modules.issuecase.entity;

import com.mybatisflex.annotation.Id;
import com.mybatisflex.annotation.KeyType;
import com.mybatisflex.annotation.Table;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * Pull Request（rr_pull_request）。
 * <p>
 * 在本项目里 PR 只有一个用途：证明"这个问题真被修了"。
 * 所以 merged / merged_at / merge_commit_sha 三个字段比代码差异更重要——
 * M5 阶段不拉 PR 的文件 diff（那是 M4 写文章时才可能要的素材），
 * 先用"有没有合并"把证据等级定下来。
 */
@Data
@Table("rr_pull_request")
public class RrPullRequest {

    @Id(keyType = KeyType.Auto)
    private Long id;

    private Long repoId;

    private Long githubPrId;

    private Integer prNumber;

    private String title;

    private String bodyText;

    /** OPEN / CLOSED */
    private String state;

    /** 1 已合并 / 0 未合并。注意"CLOSED 但未合并"= 有人试过、放弃或另修了 */
    private Integer merged;

    private String authorLogin;

    private String baseBranch;

    private String headBranch;

    /** 合并后产生的提交 SHA，能和 rr_commit.commit_sha 对上 */
    private String mergeCommitSha;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    private LocalDateTime closedAt;

    private LocalDateTime mergedAt;

    private String rawPayload;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}