package com.reporadar.client.github;

import com.reporadar.client.github.dto.*;
import com.reporadar.common.exception.BusinessException;
import com.reporadar.common.exception.ErrorCode;
import com.reporadar.config.RadarProperties;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * GitHub 只读客户端。
 * <p>
 * 为什么不用 OpenFeign：整个项目只有 GitHub 一个外部 REST 依赖，
 * RestClient 是 Spring 6 自带的同步客户端，零额外依赖、超时配置直白；
 * Feign 的价值在多个下游服务统一治理（负载均衡、熔断），这里用不上。
 * <p>
 * 红线：本类只允许 GET，不提供任何写操作（评论、开 Issue、提 PR 一律不做）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class GitHubClient {

    /** /pulls 每页条数：单页响应越小，慢网下越不容易被掐断 */
    private static final int PR_PAGE_SIZE = 10;

    private final RadarProperties props;

    private RestClient restClient;

    /**
     * 用 @PostConstruct 而不是在字段上直接 new，是因为要先拿到配置里的 baseUrl 和超时。
     * 不单独写 @Configuration 类：只有一个客户端，配置留在这里更好找。
     */
    @PostConstruct
    void init() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(props.getGithub().getTimeout());
        factory.setReadTimeout(props.getGithub().getTimeout());

        RestClient.Builder builder = RestClient.builder()
                .baseUrl(props.getGithub().getBaseUrl())
                .defaultHeader("Accept", "application/vnd.github+json")
                .defaultHeader("X-GitHub-Api-Version", "2022-11-28")
                .requestFactory(factory);

        if (props.getGithub().getToken() != null && !props.getGithub().getToken().isBlank()) {
            builder.defaultHeader("Authorization", "Bearer " + props.getGithub().getToken());
        }

        this.restClient = builder.build();

        log.info("GitHubClient 初始化完成，baseUrl={}，token={}",
                props.getGithub().getBaseUrl(),
                props.getGithub().getToken() == null || props.getGithub().getToken().isBlank() ? "未配置" : "已配置");
    }

    /**
     * 搜索仓库。
     *
     * @param query  GitHub 搜索语法，例如 "created:>=2026-11-23 fork:false"
     * @param sort   排序字段，stars / forks / updated
     * @param perPage 每页数量，GitHub 上限 100
     * @return 命中的仓库列表，接口失败时抛 BusinessException
     */
    public List<GitHubRepoItem> searchRepos(String query, String sort, int perPage) {
        URI uri = UriComponentsBuilder.fromPath("/search/repositories")
                .queryParam("q", "{q}")
                .queryParam("sort", sort)
                .queryParam("order", "desc")
                .queryParam("per_page", perPage)
                .encode()
                .buildAndExpand(query)
                .toUri();
        GitHubSearchResponse response = getWithRetry(uri, GitHubSearchResponse.class, "搜索仓库");
        if (response == null || response.getItems() == null) {
            log.warn("GitHub 搜索返回空结果，query={}", query);
            return List.of();
        }
        if (Boolean.TRUE.equals(response.getIncompleteResults())) {
            // 不完整也照常用，但要留痕，排查"候选比预期少"时能对上
            log.warn("GitHub 搜索结果不完整，query={}，total={}", query, response.getTotalCount());
        }
        return response.getItems();
    }

    /**
     * 拉仓库的 Issue 列表。
     * <p>
     * state=all 而不是只拉 open：排障案例大多是"已经关掉的"，只拉 open 等于把最好的样本扔掉。
     * since 用"最近 N 天更新过"过滤，避免一次把几千条历史 Issue 全拉下来。
     * <p>
     * 注意：返回里会混入 PR（GitHub 把 PR 当 Issue 存），调用方必须自己过滤。
     */
    public List<GitHubIssueItem> listIssues(String owner, String repo, String state, String sort,
                                            int perPage, OffsetDateTime since) {
        UriComponentsBuilder builder = UriComponentsBuilder.fromPath("/repos/{owner}/{repo}/issues")
                .queryParam("state", state)
                .queryParam("sort", sort)
                .queryParam("direction", "desc")
                .queryParam("per_page", Math.min(perPage, 100));
        if (since != null) {
            // 用 Instant 的 ISO 形式（2026-11-30T00:00:00Z）：GitHub 的 since 要求 ISO-8601，
            // 带 Z 的最保险，不受本机时区影响
            builder.queryParam("since", since.toInstant().toString());
        }
        URI uri = builder.encode().buildAndExpand(owner, repo).toUri();
        GitHubIssueItem[] items = getWithRetry(uri, GitHubIssueItem[].class,
                "拉 Issue " + owner + "/" + repo);
        return items == null ? List.of() : List.of(items);
    }

    /**
     * 拉某条 Issue 的评论。
     * <p>
     * 只在"这条 Issue 已经判定为候选案例"时才调用——
     * 每条 Issue 单独一次请求，30 条 Issue 就是 30 次配额，不加选择地拉会白白吃掉配额。
     */
    public List<GitHubIssueCommentItem> listIssueComments(String owner, String repo, int issueNumber,
                                                          int perPage) {
        URI uri = UriComponentsBuilder.fromPath("/repos/{owner}/{repo}/issues/{number}/comments")
                .queryParam("per_page", Math.min(perPage, 100))
                .encode()
                .buildAndExpand(owner, repo, issueNumber)
                .toUri();
        GitHubIssueCommentItem[] items = getWithRetry(uri, GitHubIssueCommentItem[].class,
                "拉 Issue 评论 " + owner + "/" + repo + "#" + issueNumber);
        return items == null ? List.of() : List.of(items);
    }

    /**
     * 拉 PR 列表。
     * <p>
     * 用 state=all：已合并的 PR 才是"真被修了"的证据，只拉 open 会丢掉几乎所有有价值的关系。
     * <p>
     * 为什么要分页而不是一次拉满 20 条：/pulls 返回的每条 PR 都内嵌 head / base 两个完整的仓库对象，
     * 单页 20 条的响应普遍 200KB 以上。本机到 api.github.com 的下行实测只有 6~10KB/s，
     * 这种大响应会在读超时之前被连接掐断，Jackson 报 "Unexpected end-of-input"，
     * 整个仓库的排障采集直接失败。改成每页 {@link #PR_PAGE_SIZE} 条翻页：单页响应砍半，
     * 想拿多少条就翻多少页，代价只多一两次配额。
     */
    public List<GitHubPullItem> listPulls(String owner, String repo, String state, String sort, int perPage) {
        int want = Math.min(perPage, 100);
        int pageSize = Math.min(PR_PAGE_SIZE, want);
        int pages = (want + pageSize - 1) / pageSize;

        List<GitHubPullItem> all = new ArrayList<>(want);
        for (int page = 1; page <= pages; page++) {
            URI uri = UriComponentsBuilder.fromPath("/repos/{owner}/{repo}/pulls")
                    .queryParam("state", state)
                    .queryParam("sort", sort)
                    .queryParam("direction", "desc")
                    .queryParam("per_page", pageSize)
                    .queryParam("page", page)
                    .encode()
                    .buildAndExpand(owner, repo)
                    .toUri();
            GitHubPullItem[] items = getWithRetry(uri, GitHubPullItem[].class,
                    "拉 PR " + owner + "/" + repo + " 第 " + page + " 页");
            if (items == null || items.length == 0) {
                break;
            }
            all.addAll(List.of(items));
            if (items.length < pageSize) {
                // 这一页没拉满，说明已经是最后一页，不用再白跑一次请求
                break;
            }
        }
        return all;
    }

    /**
     * 拉最近提交。
     * <p>
     * 不传 since：默认分支的最近 N 条就是"这个项目这两天在动什么"的最好摘要，
     * 而 PE 想要的是"修复这次问题的那次提交"，它必然落在最近的提交里。
     */
    public List<GitHubCommitItem> listCommits(String owner, String repo, int perPage) {
        URI uri = UriComponentsBuilder.fromPath("/repos/{owner}/{repo}/commits")
                .queryParam("per_page", Math.min(perPage, 100))
                .encode()
                .buildAndExpand(owner, repo)
                .toUri();
        GitHubCommitItem[] items = getWithRetry(uri, GitHubCommitItem[].class,
                "拉 Commit " + owner + "/" + repo);
        return items == null ? List.of() : List.of(items);
    }

    /**
     * GET 请求 + 重试。
     * <p>
     * 只对两类错误重试：429（限流）和 5xx（GitHub 侧抖动）。
     * 4xx 里的 401/403/404 重试没有意义，直接抛出去让调用方看到真实原因。
     */
    private <T> T getWithRetry(URI uri, Class<T> bodyType, String action) {
        int maxAttempts = Math.max(props.getGithub().getMaxRetry(), 0) + 1;
        RuntimeException lastError = null;

        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                ResponseEntity<T> entity = restClient.get()
                        .uri(uri)
                        .retrieve()
                        .toEntity(bodyType);

                // 打印剩余配额：排查"为什么没有数据"时，第一眼看的就是这个
                String remaining = entity.getHeaders().getFirst("X-RateLimit-Remaining");
                String reset = entity.getHeaders().getFirst("X-RateLimit-Reset");
                if (remaining != null) {
                    log.info("{} 成功，剩余配额={}，重置时间戳={}", action, remaining, reset);
                }
                return entity.getBody();

            } catch (RestClientResponseException e) {
                int status = e.getStatusCode().value();
                boolean retryable = status == 429 || status >= 500;
                log.warn("{} 失败（第 {}/{} 次），status={}，body={}",
                        action, attempt, maxAttempts, status, abbreviate(e.getResponseBodyAsString()));
                if (!retryable) {
                    // 401/403/404 这类配置或权限问题，重试只会浪费时间
                    throw new BusinessException(ErrorCode.EXTERNAL_CALL_FAILED,
                            action + " 失败：" + status + " " + e.getStatusText());
                }
                lastError = e;

            } catch (ResourceAccessException e) {
                // 连接超时、读超时都落这里
                log.warn("{} 网络异常（第 {}/{} 次）：{}", action, attempt, maxAttempts, e.getMessage());
                lastError = e;
            }

            if (attempt < maxAttempts) {
                sleepQuietly(500L * attempt * attempt);
            }
        }

        throw new BusinessException(ErrorCode.EXTERNAL_CALL_FAILED,
                action + " 重试耗尽：" + (lastError == null ? "未知原因" : lastError.getMessage()));
    }

    /**
     * 退避等待。用平方递增（0.5s、2s、4.5s）而不是固定间隔，
     * 是为了给被限流的接口留出恢复窗口。
     * 工作中断就提前返回，不吞掉 InterruptedException 的标志位。
     */
    private void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** 日志里截断响应体，避免一次 429 把几十 KB 的 HTML 打进来 */
    private String abbreviate(String text) {
        if (text == null) {
            return "";
        }
        return text.length() <= 300 ? text : text.substring(0, 300) + "...";
    }
}
