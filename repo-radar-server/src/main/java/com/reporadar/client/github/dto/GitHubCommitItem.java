package com.reporadar.client.github.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import lombok.Data;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * Commit 对象。
 * <p>
 * 嵌套结构是 GitHub 的历史包袱：提交时间、作者、信息都在 commit 子对象里，
 * 外面那层 sha 才是我们真正要存的键。
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class GitHubCommitItem {

    private String sha;

    private Commit commit;

    private List<Parent> parents;

    private String htmlUrl;

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Commit {
        private String message;
        private Person author;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Person {
        private String name;
        private String email;
        private OffsetDateTime date;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Parent {
        private String sha;
    }
}