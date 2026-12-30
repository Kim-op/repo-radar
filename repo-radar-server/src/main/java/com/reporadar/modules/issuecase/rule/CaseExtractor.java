package com.reporadar.modules.issuecase.rule;

import com.reporadar.modules.issuecase.entity.*;
import com.reporadar.modules.issuecase.enums.EvidenceLevel;
import com.reporadar.modules.issuecase.enums.ProblemType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 案例组装：把 Issue、评论、PR、提交拼成一条"人话案例 + 可追溯证据"。
 * <p>
 * 红线（整个项目最重要的一条）：**没有原文依据的字段一律留空，不许编**。
 * 所以 rootCause / fixSummary 都只从原文里摘句子；摘不到就 null，
 * 让前端显示"未确认"而不是显示一段看起来很有道理、其实是模型脑补的话。
 * M4 接模型之后，模型也只能对这些字段做改写，不能新增事实。
 */
public final class CaseExtractor {

    private static final int SUMMARY_MAX = 300;
    private static final int QUOTE_MAX = 200;
    private static final int TITLE_MAX = 200;

    /** 规避方案线索词：评论里出现这些，说明有人给了 workaround，可以当"临时解决"写进 fix_summary */
    private static final List<String> WORKAROUND_WORDS = List.of(
            "workaround", "temporarily", "manual workaround", "临时", "可以先", "绕过", "规避");

    private CaseExtractor() {
    }

    /**
     * 组装一条候选案例。调用方负责先算好 grade 和 mainMatch。
     */
    public static CaseCandidate build(String repoFullName,
                                      RrIssue issue,
                                      List<RrIssueComment> comments,
                                      LinkMatcher.Match mainMatch,
                                      RrCommit mergeCommit,
                                      CaseGrader.Grade grade) {
        RrPullRequest pr = mainMatch == null ? null : mainMatch.pr();
        boolean merged = pr != null && pr.getMerged() != null && pr.getMerged() == 1;

        // ===== 1. 案例主体 =====
        RrIssueCase entity = new RrIssueCase();
        entity.setRepoId(issue.getRepoId());
        entity.setIssueId(issue.getId());
        entity.setPrId(pr == null ? null : pr.getId());
        entity.setCaseTitle(IssueText.truncate(issue.getTitle(), TITLE_MAX));

        String summary = IssueText.firstParagraph(issue.getBodyText(), SUMMARY_MAX);
        entity.setProblemSummary(summary.isEmpty()
                ? IssueText.truncate(issue.getTitle(), SUMMARY_MAX) : summary);

        entity.setRootCause(extractRootCause(pr, comments, merged));
        entity.setFixSummary(extractFixSummary(pr, merged, issue, comments));
        entity.setModuleName(extractModule(issue, pr));

        ProblemType type = IssueText.classify(issue.getTitle(), issue.getBodyText());
        entity.setProblemType(type.name());

        entity.setFixStatus(grade.status().name());
        entity.setConfidenceLevel(grade.level().name());
        entity.setLearningValue(learningValue(type, grade, entity.getModuleName(), merged));
        // 模型版本三列 M5 阶段留空：这版案例完全由规则生成，写"模型版本"反而是假信息
        entity.setWriterModelVersion(null);
        entity.setCriticModelVersion(null);
        // 审核状态给 PENDING：M5 只负责产出，能不能对外发是 M8 的事
        entity.setReviewStatus("PENDING");

        // ===== 2. 证据链（现象 → 讨论 → 修复）=====
        List<RrIssueCaseEvidence> evidences = new ArrayList<>();
        int order = 0;

        // 证据 0：Issue 本身，永远是第一条
        evidences.add(evidence(order++, "ISSUE", issue.getId(),
                issueUrl(repoFullName, issue.getIssueNumber()),
                IssueText.truncate(IssueText.firstParagraph(issue.getBodyText(), QUOTE_MAX + 60), QUOTE_MAX + 60)));

        // 证据 1..2：最有信息量的评论（有报错原文、或解释了原因、或给了规避方案）
        for (RrIssueComment c : pickValuableComments(comments, 2)) {
            // 评论 URL 同样自己拼：GitHub 的锚点格式是 issues/编号#issuecomment-评论ID
            evidences.add(evidence(order++, "COMMENT", c.getId(),
                    commentUrl(repoFullName, issue.getIssueNumber(), c.getGithubCommentId()),
                    IssueText.truncate(IssueText.clean(c.getCommentText()), QUOTE_MAX)));
        }

        // 证据 3：关联 PR（有的话），修复动作本身的原文
        if (pr != null) {
            evidences.add(evidence(order++, "PR", pr.getId(), prUrl(repoFullName, pr.getPrNumber()),
                    IssueText.truncate(pr.getTitle() + " —— "
                                    + IssueText.firstParagraph(pr.getBodyText(), 140), QUOTE_MAX)));
        }

        // 证据 4：合并提交（有且能对上时才加），提交信息里往往写着"修了什么"
        if (mergeCommit != null) {
            evidences.add(evidence(order, "COMMIT", mergeCommit.getId(),
                    commitUrl(repoFullName, mergeCommit.getCommitSha()),
                    IssueText.truncate(firstLine(mergeCommit.getMessage()), QUOTE_MAX)));
        }

        return new CaseCandidate(repoFullName, issue, pr, grade, mainMatch, entity, evidences,
                rankScore(grade, merged, issue, comments));
    }

    /**
     * 候选排名分。
     * <p>
     * 顺序含义：证据等级 > 是否有已合并修复 > 讨论热度 > 有没有报错原文。
     * 数值没有精细含义，只用来在同一仓库里排出前 N 名；
     * 之所以显式写成"等级 ×100"，是为了让等级永远压过其他所有因素
     * （差一档证据比多十条评论重要得多）。
     */
    static int rankScore(CaseGrader.Grade grade, boolean merged, RrIssue issue,
                         List<RrIssueComment> comments) {
        int score = grade.level().getRank() * 100;
        if (merged) {
            score += 30;
        }
        score += Math.min(issue.getCommentCount() == null ? 0 : issue.getCommentCount(), 10);
        boolean anyStack = comments.stream().anyMatch(c -> IssueText.hasStackTrace(c.getCommentText()));
        if (anyStack) {
            score += 5;
        }
        return score;
    }

    /** 按分数截断：同一仓库只留前 N 条 */
    public static List<CaseCandidate> top(List<CaseCandidate> candidates, int limit) {
        return candidates.stream()
                .sorted(Comparator.comparingInt(CaseCandidate::rankScore).reversed()
                        // 同分时按 Issue 编号升序，保证重跑顺序稳定（不然列表会来回跳）
                        .thenComparing(c -> c.issue().getIssueNumber()))
                .limit(limit)
                .toList();
    }

    // ================= 字段抽取 =================

    /**
     * 根因：只从"已合并 PR 的正文"或"评论里的原因句"摘，摘不到就 null。
     * PR 正文优先，因为作者在修的时候最清楚为什么坏。
     */
    private static String extractRootCause(RrPullRequest pr, List<RrIssueComment> comments, boolean merged) {
        if (merged && pr != null) {
            String fromPr = IssueText.findCauseSentence(pr.getBodyText(), SUMMARY_MAX);
            if (fromPr != null) {
                return fromPr;
            }
        }
        for (RrIssueComment c : comments) {
            String fromComment = IssueText.findCauseSentence(c.getCommentText(), SUMMARY_MAX);
            if (fromComment != null) {
                return fromComment;
            }
        }
        return null;
    }

    /**
     * 修复方式：三种来源，按可信度取第一个。
     * 已合并 PR > 评论里的规避方案 > "已关闭但没关联 PR" 这个事实本身。
     * 注意最后一种是"事实描述"而不是结论，写清楚"未能核实"比编一句强。
     */
    private static String extractFixSummary(RrPullRequest pr, boolean merged, RrIssue issue,
                                            List<RrIssueComment> comments) {
        if (merged && pr != null) {
            String body = IssueText.firstParagraph(pr.getBodyText(), 160);
            return body.isEmpty()
                    ? "PR #" + pr.getPrNumber() + " " + pr.getTitle()
                    : "PR #" + pr.getPrNumber() + " " + pr.getTitle() + "：" + body;
        }
        for (RrIssueComment c : comments) {
            String workaround = IssueText.findSentenceWith(c.getCommentText(), WORKAROUND_WORDS, SUMMARY_MAX);
            if (workaround != null) {
                return "评论给出的规避方案：" + workaround;
            }
        }
        if ("CLOSED".equalsIgnoreCase(issue.getState())) {
            return "Issue 已关闭，但未关联到已合并的 PR，修复方式未能核实";
        }
        return null;
    }

    /** 涉及模块：优先 Issue 里提到的路径，其次 PR 里提到的路径 */
    private static String extractModule(RrIssue issue, RrPullRequest pr) {
        List<String> paths = IssueText.codePaths(issue.getBodyText());
        if (paths.isEmpty() && pr != null) {
            paths = IssueText.codePaths((pr.getTitle() == null ? "" : pr.getTitle())
                    + "\n" + (pr.getBodyText() == null ? "" : pr.getBodyText()));
        }
        return paths.isEmpty() ? null : IssueText.moduleOf(paths.get(0));
    }

    /**
     * 学习价值：一句人话，告诉读者"这条案例值得学什么"。
     * <p>
     * 模板化生成，不调用模型：这一句是摘要性质的话，可以由"类型 + 证据档位 + 是否有修复"推出来。
     * 证据不足时明确写"暂时学不到东西"，这是诚实，不是偷懒。
     */
    private static String learningValue(ProblemType type, CaseGrader.Grade grade, String module, boolean merged) {
        if (grade.level() == EvidenceLevel.NONE) {
            return "证据不足：只有现象描述，没有报错或复现路径，暂不作为排障参考。";
        }
        String how = switch (type) {
            case DEPENDENCY -> "依赖问题的典型排查顺序：先看报错里的包名和版本，再核对 lockfile 有没有漂移，最后才是换版本试";
            case BUILD -> "构建问题的典型排查顺序：先在本地最小复现，再看构建配置（入口、target、loader）和环境差异";
            case RUNTIME_ERROR -> "运行时异常的典型排查顺序：先读堆栈最底部那层自己的代码，再顺着调用链往回找输入";
            case CONFIG -> "配置问题的典型排查顺序：先确认配置真的被读到了（打印生效值），再查环境变量优先级";
            case PERFORMANCE -> "性能问题的典型排查顺序：先量（打点/火焰图）再猜，没有基线的优化都是猜测";
            case DATA -> "数据问题的典型排查顺序：先看影响范围（多少条、哪些用户），再查写入路径和事务边界";
            case API -> "接口问题的典型排查顺序：先看请求和响应原文，再核对鉴权、限流和参数序列化";
            case OTHER -> "问题分类证据不足，但可以学习它的信息收集方式：报错原文、复现步骤、环境版本";
        };
        String fix = merged
                ? "再看这次合并的改动为什么能解决它——这是从'看懂报错'到'会修'的关键一步。"
                : "注意它还没有可验证的修复，读的时候只当'现象案例'，别当结论。";
        // 模块名抽不到时不要硬凑一句"发生在相关模块"，那等于没信息
        return module == null ? how + "。" + fix : how + "，本案发生在 " + module + "。" + fix;
    }

    /** 挑最有信息量的评论：含报错 > 含原因 > 含修复/规避，最多 n 条 */
    private static List<RrIssueComment> pickValuableComments(List<RrIssueComment> comments, int n) {
        if (comments == null || comments.isEmpty()) {
            return List.of();
        }
        List<RrIssueComment> sorted = comments.stream()
                .sorted(Comparator.comparingInt((RrIssueComment c) -> commentValue(c)).reversed()
                        .thenComparing(c -> c.getCreatedAt() == null ? java.time.LocalDateTime.MAX : c.getCreatedAt()))
                .toList();
        List<RrIssueComment> picked = new ArrayList<>();
        for (RrIssueComment c : sorted) {
            if (picked.size() >= n) {
                break;
            }
            if (commentValue(c) > 0) {
                picked.add(c);
            }
        }
        return picked;
    }

    private static int commentValue(RrIssueComment c) {
        String text = c.getCommentText();
        if (text == null || text.isBlank() || IssueText.clean(text).length() < 20) {
            return 0;
        }
        int score = 1;
        if (IssueText.hasStackTrace(text)) {
            score += 3;
        }
        if (IssueText.findCauseSentence(text, SUMMARY_MAX) != null) {
            score += 2;
        }
        if (IssueText.findSentenceWith(text, WORKAROUND_WORDS, SUMMARY_MAX) != null) {
            score += 2;
        }
        return score;
    }

    // ================= 小工具 =================

    private static RrIssueCaseEvidence evidence(int order, String type, Long sourceId,
                                                String url, String quote) {
        RrIssueCaseEvidence e = new RrIssueCaseEvidence();
        e.setEvidenceType(type);
        e.setSourceId(sourceId);
        e.setSourceUrl(url);
        e.setQuoteText(quote);
        e.setEvidenceOrder(order);
        return e;
    }

    /** Issue URL 用"仓库名 + 编号"拼，因为 rr_issue 表没存 html_url 列 */
    private static String issueUrl(String repoFullName, Integer number) {
        return repoFullName == null || number == null ? null
                : "https://github.com/" + repoFullName + "/issues/" + number;
    }

    /** 评论的深链接：issues/{编号}#issuecomment-{gei_评论ID}，点进去直接定位到那条评论 */
    private static String commentUrl(String repoFullName, Integer issueNumber, Long githubCommentId) {
        if (repoFullName == null || issueNumber == null || githubCommentId == null) {
            return null;
        }
        return "https://github.com/" + repoFullName + "/issues/" + issueNumber
                + "#issuecomment-" + githubCommentId;
    }

    private static String prUrl(String repoFullName, Integer number) {        return repoFullName == null || number == null ? null
                : "https://github.com/" + repoFullName + "/pull/" + number;
    }

    private static String commitUrl(String repoFullName, String sha) {
        return repoFullName == null || sha == null ? null
                : "https://github.com/" + repoFullName + "/commit/" + sha;
    }

    private static String firstLine(String text) {
        if (text == null) {
            return "";
        }
        int nl = text.indexOf('\n');
        return (nl > 0 ? text.substring(0, nl) : text).strip();
    }
}