package com.reporadar.modules.issuecase.rule;

import com.reporadar.modules.issuecase.entity.RrIssue;
import com.reporadar.modules.issuecase.entity.RrPullRequest;
import com.reporadar.modules.issuecase.enums.EvidenceLevel;
import com.reporadar.modules.issuecase.enums.LinkType;

import java.time.Duration;
import java.util.*;

/**
 * Issue ↔ PR 关联匹配。
 * <p>
 * 三层匹配，从硬到软：
 * ① KEYWORD：PR 里有修复动词 + 这个 Issue 的编号 → 作者自己声明了因果，最可信；
 * ② REFERENCE：PR 里只是提到编号（related to #12）→ 有关系但不一定是修它；
 * ③ TIME_MODULE：没有编号，但 PR 在 Issue 创建后 14 天内合并，且两边提到同一批代码路径 → 统计巧合。
 * <p>
 * 为什么必须分级而不是"匹配上就算"：
 * 案例里要写"这个问题是被 PR #45 修好的"，写错了就是事实性错误。
 * 分级之后，只有 STRONG 才允许进案例的"修复方式"，MEDIUM/WEAK 只能当线索。
 */
public final class LinkMatcher {

    /** TIME_MODULE 的时间窗口：超过两周还挨着，基本是巧合 */
    private static final int TIME_WINDOW_DAYS = 14;

    private LinkMatcher() {
    }

    /** 一条匹配结果，带上"为什么匹配上"的原文片段 */
    public record Match(RrPullRequest pr, LinkType type, EvidenceLevel confidence, String evidence) {
    }

    /**
     * 对一条 Issue 和一批 PR 做匹配。
     *
     * @param issue      Issue
     * @param prs        同仓库已入库的 PR（已按合并时间倒序）
     * @param issuePaths Issue 正文里提到的代码路径
     * @return 匹配结果，按可信度从高到低排好序
     */
    public static List<Match> match(RrIssue issue, List<RrPullRequest> prs, List<String> issuePaths) {
        List<Match> matches = new ArrayList<>();
        if (prs == null || prs.isEmpty() || issue == null) {
            return matches;
        }
        Set<Integer> issueNumbers = Set.of(issue.getIssueNumber());

        for (RrPullRequest pr : prs) {
            String text = (pr.getTitle() == null ? "" : pr.getTitle())
                    + "\n" + (pr.getBodyText() == null ? "" : pr.getBodyText());

            // ① / ② 编号命中
            Set<Integer> refs = IssueText.issueRefs(text);
            if (!refs.isEmpty() && refs.stream().anyMatch(issueNumbers::contains)) {
                String sentence = IssueText.findSentenceWith(text, List.of("#" + issue.getIssueNumber()), 240);
                boolean fix = IssueText.hasFixKeyword(text);
                matches.add(new Match(pr,
                        fix ? LinkType.KEYWORD : LinkType.REFERENCE,
                        fix ? EvidenceLevel.STRONG : EvidenceLevel.MEDIUM,
                        sentence == null ? "PR 正文提到 #" + issue.getIssueNumber() : sentence));
                continue;
            }

            // ③ 时间 + 模块：没有编号时的兜底
            if (pr.getMerged() != null && pr.getMerged() == 1 && pr.getMergedAt() != null
                    && issue.getCreatedAt() != null) {
                long days = Duration.between(issue.getCreatedAt(), pr.getMergedAt()).toDays();
                if (days >= 0 && days <= TIME_WINDOW_DAYS) {
                    List<String> prPaths = IssueText.codePaths(text);
                    String shared = firstSharedPath(issuePaths, prPaths);
                    if (shared != null) {
                        matches.add(new Match(pr, LinkType.TIME_MODULE, EvidenceLevel.WEAK,
                                "PR 在 Issue 创建后 " + days + " 天合并，且双方都提到 " + shared));
                    }
                }
            }
        }

        // 排序：先按可信度，再按"已合并优先"，最后按合并时间近的排前面。
        // 成案时只取第一条当"主 PR"，所以这个顺序直接决定案例引哪条 PR
        matches.sort(Comparator
                .comparingInt((Match m) -> m.confidence().getRank()).reversed()
                .thenComparing(m -> m.pr().getMerged() != null && m.pr().getMerged() == 1 ? 0 : 1)
                .thenComparing(m -> m.pr().getMergedAt() == null ? java.time.LocalDateTime.MIN : m.pr().getMergedAt(),
                        Comparator.reverseOrder()));
        return matches;
    }

    /** 两个路径列表里第一个"同模块"的路径（按前两级目录比），没有则 null */
    private static String firstSharedPath(List<String> issuePaths, List<String> prPaths) {
        if (issuePaths == null || issuePaths.isEmpty() || prPaths == null || prPaths.isEmpty()) {
            return null;
        }
        Set<String> issueModules = new HashSet<>();
        for (String p : issuePaths) {
            String module = IssueText.moduleOf(p);
            if (module != null) {
                issueModules.add(module);
            }
        }
        for (String p : prPaths) {
            String module = IssueText.moduleOf(p);
            if (module != null && issueModules.contains(module)) {
                return p;
            }
        }
        return null;
    }
}