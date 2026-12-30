package com.reporadar.client.github.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import lombok.Data;

import java.time.OffsetDateTime;

/**
 * Pull Request 对象。
 * <p>
 * 排障分析里 PR 的作用是"证明这个问题真被修了"：
 * merged=true + mergedAt 有值 = 有可验证的修复；
 * 只有 PR 没合并 = 有人试过但没成，只能算线索。
 * mergeCommitSha 留着，是为了能和 rr_commit 对上，把"修复提交"也变成一条证据。
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class GitHubPullItem {

    private Long id;

    private Integer number;

    private String title;

    private String body;

    private String state;

    private Boolean merged;

    private GitHubIssueItem.Author user;

    private Branch base;

    private Branch head;

    private String mergeCommitSha;

    private OffsetDateTime createdAt;

    private OffsetDateTime updatedAt;

    private OffsetDateTime closedAt;

    private OffsetDateTime mergedAt;

    private String htmlUrl;

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Branch {
        private String ref;
    }
}