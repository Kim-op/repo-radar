package com.reporadar.client.github.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import lombok.Data;

import java.time.OffsetDateTime;

/**
 * Issue 评论对象。
 * <p>
 * 只用四个字段：谁说的、说了什么、什么时候、原文链接。
 * 评论是"根因"和"临时规避方案"最常出现的地方，M5 的案例证据主要靠它。
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class GitHubIssueCommentItem {

    private Long id;

    private GitHubIssueItem.Author user;

    private String body;

    private OffsetDateTime createdAt;

    private OffsetDateTime updatedAt;

    private String htmlUrl;
}