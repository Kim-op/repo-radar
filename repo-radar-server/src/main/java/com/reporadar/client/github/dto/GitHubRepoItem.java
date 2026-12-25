package com.reporadar.client.github.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import lombok.Data;

import java.time.OffsetDateTime;

/**
 * GitHub 仓库对象（只映射我们用得到的字段）。
 * <p>
 * GitHub 返回的是 snake_case，这里用 @JsonNaming 统一做转换，
 * 比每个字段写 @JsonProperty 少一半样板代码；加 @JsonIgnoreProperties 是为了
 * GitHub 以后新增字段时不至于反序列化失败。
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class GitHubRepoItem {

    /** GitHub 侧仓库唯一 ID，比 full_name 稳定（仓库改名 full_name 会变） */
    private Long id;

    private String name;

    private String fullName;

    private Owner owner;

    private String htmlUrl;

    private String description;

    private String homepage;

    private String language;

    private License license;

    private String defaultBranch;

    private Boolean fork;

    private Boolean archived;

    private Boolean disabled;

    private Integer stargazersCount;

    private Integer forksCount;

    private Integer openIssuesCount;

    private OffsetDateTime pushedAt;

    private OffsetDateTime createdAt;

    private OffsetDateTime updatedAt;

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Owner {
        private String login;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class License {
        private String key;
        private String name;
        private String spdxId;
    }
}