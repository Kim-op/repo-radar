package com.reporadar.client.github.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import lombok.Data;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * GitHub Issue 对象（只映射排障分析会用到的字段）。
 * <p>
 * 注意一个坑：GitHub 的 /issues 接口会把 Pull Request 一起返回——
 * PR 在 GitHub 内部就是一种特殊的 Issue，返回体里多一个 pull_request 字段。
 * 所以这里保留 pullRequest 字段，采集时"有它就跳过"，否则 rr_issue 里会混进一堆 PR。
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class GitHubIssueItem {

    private Long id;

    private Integer number;

    private String title;

    private String body;

    private String state;

    /** 关闭原因：COMPLETED / NOT_PLANNED / 空。用来区分"修好了"和"不打算修" */
    private String stateReason;

    private Author user;

    private List<Label> labels;

    private Integer comments;

    private OffsetDateTime createdAt;

    private OffsetDateTime updatedAt;

    private OffsetDateTime closedAt;

    private String htmlUrl;

    /** 非空说明这是一条 PR，不是真 Issue —— 采集时要跳过 */
    private PullRequestRef pullRequest;

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Author {
        private String login;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Label {
        private String name;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class PullRequestRef {
        private String url;
    }
}