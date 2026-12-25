package com.reporadar.client.github.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import lombok.Data;

import java.util.List;

/**
 * GitHub 搜索接口的响应包装。
 * <p>
 * GET /search/repositories 返回的是 { total_count, incomplete_results, items[] }，
 * 外面这层不解析就没法拿到 items。
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class GitHubSearchResponse {

    private Integer totalCount;

    /** 搜索结果不完整（GitHub 侧超时截断），我们可以照常用，但记一笔便于排查 */
    private Boolean incompleteResults;

    private List<GitHubRepoItem> items;
}