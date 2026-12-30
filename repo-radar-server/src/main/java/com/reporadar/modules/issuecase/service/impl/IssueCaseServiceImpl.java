package com.reporadar.modules.issuecase.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.reporadar.client.github.GitHubClient;
import com.reporadar.client.github.dto.GitHubCommitItem;
import com.reporadar.client.github.dto.GitHubIssueCommentItem;
import com.reporadar.client.github.dto.GitHubIssueItem;
import com.reporadar.client.github.dto.GitHubPullItem;
import com.reporadar.config.RadarProperties;
import com.reporadar.modules.collect.entity.RrRepo;
import com.reporadar.modules.collect.mapper.RrRepoMapper;
import com.reporadar.modules.issuecase.entity.*;
import com.reporadar.modules.issuecase.enums.EvidenceLevel;
import com.reporadar.modules.issuecase.enums.FixStatus;
import com.reporadar.modules.issuecase.enums.ProblemType;
import com.reporadar.modules.issuecase.mapper.*;
import com.reporadar.modules.issuecase.rule.*;
import com.reporadar.modules.issuecase.service.IssueCaseService;
import com.reporadar.modules.issuecase.vo.CaseVO;
import com.reporadar.modules.issuecase.vo.EvidenceVO;
import com.reporadar.modules.issuecase.vo.FetchResultVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.*;

/**
 * 排障分析实现（M5）。
 * <p>
 * 六步流水线，每个仓库走一遍：
 * ① 拉 Issue / PR / Commit 落库（三个请求，量大但必须全拉：成案要靠它们互相印证）；
 * ② 用"正文质量 + 是否有堆栈/复现 + 有没有关联修复 + 评论数"粗排，挑出候选 Issue；
 * ③ 只对候选 Issue 拉评论（每条 Issue 一次请求，不加选择地拉会白吃配额）；
 * ④ 做 Issue↔PR 关联分级（KEYWORD / REFERENCE / TIME_MODULE）；
 * ⑤ 评级 + 组装案例 + 证据链；
 * ⑥ 按仓库取前 N 条落库（N = pipeline.case-per-repo，默认 3）。
 * <p>
 * 为什么整体不开一个大事务：
 * 10 个仓库、几百次外部调用、几十秒起步，把这一坨放进一个事务里，
 * 中途任何一次网络抖动都会让前面 9 个仓库白干，而且事务开着期间表被锁。
 * 这里的每一步都是幂等 upsert（先查再插或改），跑挂了重跑一遍就行，
 * 所以选择"逐仓库容错 + 单仓库内即时落库"：一个仓库失败，只记日志继续下一个。
 * @author Cammy
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class IssueCaseServiceImpl implements IssueCaseService {

    private final GitHubClient githubClient;
    private final RrRepoMapper repoMapper;
    private final RrIssueMapper issueMapper;
    private final RrIssueCommentMapper commentMapper;
    private final RrPullRequestMapper prMapper;
    private final RrCommitMapper commitMapper;
    private final RrIssuePrLinkMapper linkMapper;
    private final RrIssueCaseMapper caseMapper;
    private final RrIssueCaseEvidenceMapper evidenceMapper;
    private final RadarProperties props;
    private final ObjectMapper objectMapper;

    /**
     * synchronized 的理由和 M2/M3 一样：同一天连点两次"触发"没有任何意义，
     * 而且两个线程同时 upsert 同一批 Issue 会互相撞唯一键，日志上全是噪音。
     * 单机原型用 synchronized 最省事；真要水平扩展得换成分布式锁（M3 已在面试口径里做过这套）。
     */
    @Override
    public synchronized FetchResultVO fetch(LocalDate date) {
        long start = System.currentTimeMillis();
        LocalDate target = date == null ? LocalDate.now() : date;
        RadarProperties.IssueCase cfg = props.getIssueCase();

        FetchResultVO result = new FetchResultVO();
        result.setDate(target);
        result.setRuleVersion(cfg.getRuleVersion());

        List<RrRepo> repos = repoMapper.selectSelectedByDate(target, props.getScore().getRuleVersion());
        if (repos.isEmpty()) {
            // 空跑不是异常：可能今天还没评分。返回 0，让调用方自己决定要不要先跑 M3
            log.warn("{} 没有入选仓库（selected=1），先跑 M3 评分再来做排障分析", target);
            fillEmpty(result, start);
            return result;
        }

        Stat stat = new Stat();
        for (RrRepo repo : repos) {
            try {
                processRepo(repo, target, cfg, stat);
            } catch (Exception e) {
                // 单仓库失败不影响其他仓库：可能是仓库改名、被归档、或者某条 Issue 返回 404
                log.error("仓库 {} 排障采集失败：{}", repo.getFullName(), e.getMessage(), e);
            }
        }

        result.setRepoCount(repos.size());
        result.setIssueCount(stat.issues);
        result.setCommentCount(stat.comments);
        result.setPrCount(stat.prs);
        result.setCommitCount(stat.commits);
        result.setCaseCount(stat.cases);
        result.setEvidenceCount(stat.evidences);
        result.setLevelDistribution(new TreeMap<>(stat.levels));
        result.setStatusDistribution(new TreeMap<>(stat.statuses));
        result.setCasePerRepo(stat.casePerRepo);
        result.setCostMs(System.currentTimeMillis() - start);

        log.info("{} 排障分析完成：仓库 {}，Issue {}，评论 {}，PR {}，Commit {}，案例 {}（证据 {}），耗时 {}ms",
                target, repos.size(), stat.issues, stat.comments, stat.prs, stat.commits,
                stat.cases, stat.evidences, result.getCostMs());
        return result;
    }
    // ===================== 单个仓库的流水线 =====================

    private void processRepo(RrRepo repo, LocalDate date, RadarProperties.IssueCase cfg, Stat stat) {
        String owner = repo.getOwnerLogin();
        String name = repo.getRepoName();
        String fullName = repo.getFullName();
        if (owner == null || name == null) {
            log.warn("仓库 {} 缺少 owner/name 字段，跳过", fullName);
            return;
        }

        // ===== ① 拉 Issue / PR / Commit =====
        OffsetDateTime since = date.minusDays(props.getPipeline().getIssueDays())
                .atStartOfDay().atOffset(ZoneOffset.UTC);

        List<GitHubIssueItem> rawIssues = githubClient.listIssues(owner, name, "all", "updated",
                cfg.getIssuePerRepo(), since);
        // GitHub 把 PR 也放在 /issues 里返回，必须按 pull_request 字段剔掉，否则 rr_issue 里混进 PR
        List<GitHubIssueItem> issues = rawIssues.stream()
                .filter(i -> i.getPullRequest() == null)
                .toList();
        log.info("{} 拉到 Issue {} 条（原始 {} 条，剔除 PR {} 条）",
                fullName, issues.size(), rawIssues.size(), rawIssues.size() - issues.size());

        Map<Integer, RrIssue> issueByNumber = new LinkedHashMap<>();
        for (GitHubIssueItem item : issues) {
            RrIssue saved = upsertIssue(repo, item);
            issueByNumber.put(item.getNumber(), saved);
            stat.issues++;
        }

        List<GitHubPullItem> pulls = githubClient.listPulls(owner, name, "all", "updated", cfg.getPrPerRepo());
        List<RrPullRequest> prRecords = new ArrayList<>();
        for (GitHubPullItem item : pulls) {
            prRecords.add(upsertPull(repo, item));
            stat.prs++;
        }

        List<GitHubCommitItem> commits = githubClient.listCommits(owner, name, cfg.getCommitPerRepo());
        Map<String, RrCommit> commitBySha = new HashMap<>();
        for (GitHubCommitItem item : commits) {
            RrCommit saved = upsertCommit(repo, item);
            commitBySha.put(item.getSha(), saved);
            stat.commits++;
        }

        // ===== ② 粗排候选 Issue =====
        // 关联匹配只用 issue + pr，不依赖评论，所以可以放在拉评论之前
        Map<Integer, List<LinkMatcher.Match>> matchesByNumber = new HashMap<>();
        Map<Integer, List<String>> issuePathsByNumber = new HashMap<>();
        for (RrIssue issue : issueByNumber.values()) {
            List<String> paths = IssueText.codePaths(issue.getBodyText());
            issuePathsByNumber.put(issue.getIssueNumber(), paths);
            matchesByNumber.put(issue.getIssueNumber(), LinkMatcher.match(issue, prRecords, paths));
        }

        int poolSize = Math.max(1, cfg.getCasePerRepo() * cfg.getCandidateMultiplier());
        List<RrIssue> pool = issueByNumber.values().stream()
                .sorted(Comparator.comparingInt((RrIssue i) -> prelimScore(i, matchesByNumber.get(i.getIssueNumber())))
                        .reversed()
                        .thenComparing(RrIssue::getIssueNumber))
                .limit(poolSize)
                .toList();

        // ===== ③ 只对候选拉评论 =====
        Map<Integer, List<RrIssueComment>> commentsByNumber = new HashMap<>();
        for (RrIssue issue : pool) {
            List<GitHubIssueCommentItem> raw = githubClient.listIssueComments(
                    owner, name, issue.getIssueNumber(), cfg.getCommentPerIssue());
            commentMapper.deleteByIssueId(issue.getId());
            List<RrIssueComment> saved = new ArrayList<>();
            for (GitHubIssueCommentItem item : raw) {
                saved.add(insertComment(issue.getId(), item));
                stat.comments++;
            }
            commentsByNumber.put(issue.getIssueNumber(), saved);
        }

        // ===== ④ 关联关系落库（只存候选 Issue 的，避免关系表被几十条弱关联灌满）=====
        for (RrIssue issue : pool) {
            linkMapper.deleteByIssueId(issue.getId());
            for (LinkMatcher.Match match : matchesByNumber.get(issue.getIssueNumber())) {
                insertLink(issue.getId(), match);
            }
        }

        // ===== ⑤ 评级 + 组装案例 =====
        List<CaseCandidate> candidates = new ArrayList<>();
        for (RrIssue issue : pool) {
            List<LinkMatcher.Match> matches = matchesByNumber.get(issue.getIssueNumber());
            LinkMatcher.Match mainMatch = matches.isEmpty() ? null : matches.get(0);
            boolean mergedFix = mainMatch != null && mainMatch.pr().getMerged() != null
                    && mainMatch.pr().getMerged() == 1;
            List<RrIssueComment> comments = commentsByNumber.getOrDefault(issue.getIssueNumber(), List.of());

            CaseGrader.Grade grade = CaseGrader.grade(issue, comments, mainMatch == null ? null : mainMatch.pr(),
                    mergedFix);

            // 合并提交：PR 合并后产生的那个 SHA，能在本轮提交里对上才当证据用（对不上就不硬凑）
            RrCommit mergeCommit = null;
            if (mergedFix && mainMatch.pr().getMergeCommitSha() != null) {
                mergeCommit = commitBySha.get(mainMatch.pr().getMergeCommitSha());
            }

            candidates.add(CaseExtractor.build(fullName, issue, comments, mainMatch, mergeCommit, grade));
        }

        // ===== ⑥ 取前 N 条落库 =====
        List<CaseCandidate> top = CaseExtractor.top(candidates, cfg.getCasePerRepo());
        int savedCases = 0;
        for (CaseCandidate candidate : top) {
            saveCaseWithEvidence(candidate, stat);
            savedCases++;
        }
        stat.casePerRepo.put(fullName, savedCases);
        log.info("{} 成案 {} 条（候选池 {} 条）", fullName, savedCases, candidates.size());
    }

    /**
     * 粗排分：只用来决定"哪些 Issue 值得花一次请求去拉评论"。
     * <p>
     * 和最终的 rankScore 不是一个东西——这里没有评论信息，权重也更粗。
     * 之所以敢粗：poolSize 是最终名额的 2 倍，只要别把明显没戏的 Issue 排进来，
     * 漏掉的边缘样本不影响最终结果。
     */
    private int prelimScore(RrIssue issue, List<LinkMatcher.Match> matches) {
        int score = 0;
        if (IssueText.meaningfulLength(issue.getBodyText()) >= CaseGrader.MIN_BODY_LENGTH) {
            score += 2;
        }
        if (IssueText.hasStackTrace(issue.getBodyText())) {
            score += 3;
        }
        if (IssueText.hasReproSteps(issue.getBodyText())) {
            score += 3;
        }
        boolean hasMergedFix = matches != null && matches.stream()
                .anyMatch(m -> m.pr().getMerged() != null && m.pr().getMerged() == 1);
        if (hasMergedFix) {
            score += 4;
        }
        score += Math.min(issue.getCommentCount() == null ? 0 : issue.getCommentCount(), 5);
        return score;
    }

    // ===================== 落库（全部幂等 upsert）=====================

    private RrIssue upsertIssue(RrRepo repo, GitHubIssueItem item) {
        RrIssue existing = issueMapper.selectByGithubId(item.getId());
        RrIssue record = existing != null ? existing : new RrIssue();
        record.setRepoId(repo.getId());
        record.setGithubIssueId(item.getId());
        record.setIssueNumber(item.getNumber());
        record.setTitle(IssueText.truncate(item.getTitle(), 900));
        record.setBodyText(item.getBody());
        record.setState(item.getState());
        record.setStateReason(item.getStateReason());
        record.setAuthorLogin(item.getUser() == null ? null : item.getUser().getLogin());
        record.setLabelsJson(labelsJson(item));
        record.setCommentCount(item.getComments() == null ? 0 : item.getComments());
        record.setCreatedAt(toLocal(item.getCreatedAt()));
        record.setUpdatedAt(toLocal(item.getUpdatedAt()));
        record.setClosedAt(toLocal(item.getClosedAt()));
        record.setRawPayload(toJson(item));
        saveQuietly(() -> {
            if (existing == null) {
                issueMapper.insertSelective(record);
            } else {
                issueMapper.update(record, false);
            }
        }, "Issue #" + item.getNumber());
        return record;
    }

    private RrPullRequest upsertPull(RrRepo repo, GitHubPullItem item) {
        RrPullRequest existing = prMapper.selectByGithubId(item.getId());
        RrPullRequest record = existing != null ? existing : new RrPullRequest();
        record.setRepoId(repo.getId());
        record.setGithubPrId(item.getId());
        record.setPrNumber(item.getNumber());
        record.setTitle(IssueText.truncate(item.getTitle(), 900));
        record.setBodyText(item.getBody());
        record.setState(item.getState());
        record.setMerged(Boolean.TRUE.equals(item.getMerged()) ? 1 : 0);
        record.setAuthorLogin(item.getUser() == null ? null : item.getUser().getLogin());
        record.setBaseBranch(item.getBase() == null ? null : item.getBase().getRef());
        record.setHeadBranch(item.getHead() == null ? null : item.getHead().getRef());
        record.setMergeCommitSha(item.getMergeCommitSha());
        record.setCreatedAt(toLocal(item.getCreatedAt()));
        record.setUpdatedAt(toLocal(item.getUpdatedAt()));
        record.setClosedAt(toLocal(item.getClosedAt()));
        record.setMergedAt(toLocal(item.getMergedAt()));
        record.setRawPayload(toJson(item));
        saveQuietly(() -> {
            if (existing == null) {
                prMapper.insertSelective(record);
            } else {
                prMapper.update(record, false);
            }
        }, "PR #" + item.getNumber());
        return record;
    }

    private RrCommit upsertCommit(RrRepo repo, GitHubCommitItem item) {
        RrCommit existing = commitMapper.selectByRepoSha(repo.getId(), item.getSha());
        RrCommit record = existing != null ? existing : new RrCommit();
        record.setRepoId(repo.getId());
        record.setCommitSha(item.getSha());
        String message = item.getCommit() == null ? "" : item.getCommit().getMessage();
        record.setMessage(IssueText.truncate(message == null ? "" : message, 8000));
        if (item.getCommit() != null && item.getCommit().getAuthor() != null) {
            record.setAuthorName(item.getCommit().getAuthor().getName());
            record.setAuthorEmail(item.getCommit().getAuthor().getEmail());
            record.setCommittedAt(toLocal(item.getCommit().getAuthor().getDate()));
        }
        record.setParentSha(item.getParents() == null || item.getParents().isEmpty()
                ? null : item.getParents().get(0).getSha());
        record.setRawPayload(toJson(item));
        saveQuietly(() -> {
            if (existing == null) {
                commitMapper.insertSelective(record);
            } else {
                commitMapper.update(record, false);
            }
        }, "commit " + (item.getSha() == null ? "?" : item.getSha().substring(0, 7)));
        return record;
    }

    private RrIssueComment insertComment(Long issueId, GitHubIssueCommentItem item) {
        RrIssueComment record = new RrIssueComment();
        record.setIssueId(issueId);
        record.setGithubCommentId(item.getId());
        record.setAuthorLogin(item.getUser() == null ? null : item.getUser().getLogin());
        record.setCommentText(item.getBody() == null ? "" : item.getBody());
        record.setCreatedAt(toLocal(item.getCreatedAt()));
        record.setUpdatedAt(toLocal(item.getUpdatedAt()));
        record.setRawPayload(toJson(item));
        saveQuietly(() -> commentMapper.insertSelective(record), "comment " + item.getId());
        return record;
    }

    private void insertLink(Long issueId, LinkMatcher.Match match) {
        RrIssuePrLink link = new RrIssuePrLink();
        link.setIssueId(issueId);
        link.setPrId(match.pr().getId());
        link.setLinkType(match.type().name());
        link.setConfidenceLevel(match.confidence().name());
        link.setEvidenceText(IssueText.truncate(match.evidence(), 1900));
        saveQuietly(() -> linkMapper.insertSelective(link), "link issue=" + issueId + " pr=" + match.pr().getId());
    }

    /**
     * 案例 + 证据一起写。
     * <p>
     * 案例按 issue_id upsert（UK 保证唯一）；证据没有唯一键，所以"先删后插"整批替换，
     * 这样重跑不会出现"旧证据 + 新证据"两份并存的鬼故事。
     */
    private void saveCaseWithEvidence(CaseCandidate candidate, Stat stat) {
        RrIssueCase entity = candidate.entity();
        RrIssueCase existing = caseMapper.selectByIssueId(entity.getIssueId());

        RrIssueCase record = existing != null ? existing : entity;
        if (existing != null) {
            // 复用已有行：create_time 要保留，不能每次重跑都把"第一次是哪天建的"覆盖掉
            record.setPrId(entity.getPrId());
            record.setCaseTitle(entity.getCaseTitle());
            record.setProblemSummary(entity.getProblemSummary());
            record.setRootCause(entity.getRootCause());
            record.setFixSummary(entity.getFixSummary());
            record.setModuleName(entity.getModuleName());
            record.setProblemType(entity.getProblemType());
            record.setFixStatus(entity.getFixStatus());
            record.setConfidenceLevel(entity.getConfidenceLevel());
            record.setLearningValue(entity.getLearningValue());
            // 审核状态不覆盖：M8 可能已经审核过，重跑采集不该把审核结果打回 PENDING
        }
        saveQuietly(() -> {
            if (existing == null) {
                caseMapper.insertSelective(record);
            } else {
                caseMapper.update(record, false);
            }
        }, "case issue=" + record.getIssueId());

        evidenceMapper.deleteByCaseId(record.getId());
        for (RrIssueCaseEvidence evidence : candidate.evidences()) {
            evidence.setCaseId(record.getId());
            saveQuietly(() -> evidenceMapper.insertSelective(evidence), "evidence case=" + record.getId());
            stat.evidences++;
        }

        stat.cases++;
        stat.levels.merge(record.getConfidenceLevel(), 1, Integer::sum);
        stat.statuses.merge(record.getFixStatus(), 1, Integer::sum);
    }

    // ===================== 查询 =====================

    @Override
    public List<CaseVO> cases(LocalDate date, Long repoId) {
        LocalDate target = date == null ? LocalDate.now() : date;
        List<Long> repoIds = new ArrayList<>();
        if (repoId != null) {
            repoIds = List.of(repoId);
        } else {
            repoIds = repoMapper.selectSelectedByDate(target, props.getScore().getRuleVersion())
                    .stream().map(RrRepo::getId).toList();
        }
        if (repoIds.isEmpty()) {
            return List.of();
        }
        List<CaseVO> list = caseMapper.selectByRepoIds(repoIds);
        for (CaseVO vo : list) {
            // 枚举名 + 中文标签都带上：前端不用再维护一份翻译表
            vo.setProblemTypeLabel(labelOfProblemType(vo.getProblemType()));
            vo.setFixStatusLabel(labelOfFixStatus(vo.getFixStatus()));
            vo.setConfidenceLevelLabel(labelOfLevel(vo.getConfidenceLevel()));
            List<EvidenceVO> evidences = evidenceMapper.selectByCaseId(vo.getId());
            vo.setEvidences(evidences);
            vo.setEvidenceCount(evidences.size());
        }
        return list;
    }

    // ===================== 小工具 =====================

    /**
     * 统一包一层唯一键冲突：并发或历史脏数据撞键时记一条 warn 就够了，
     * 不该让一个仓库的采集整体失败（前面已经入库的几百条不能白拉）。
     */
    private void saveQuietly(Runnable action, String what) {
        try {
            action.run();
        } catch (DuplicateKeyException e) {
            log.warn("{} 撞唯一键，跳过本条（并发或历史重复数据）", what);
        }
    }

    private String labelsJson(GitHubIssueItem item) {
        if (item.getLabels() == null || item.getLabels().isEmpty()) {
            return null;
        }
        List<String> names = item.getLabels().stream()
                .map(GitHubIssueItem.Label::getName)
                .filter(n -> n != null)
                .toList();
        return names.isEmpty() ? null : toJson(names);
    }

    /** 原始 JSON 留档：解析出错时能回看 GitHub 到底返回了什么 */
    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            log.warn("原始 JSON 序列化失败：{}", e.getMessage());
            return null;
        }
    }

    /** GitHub 时间统一折算成 UTC 的 LocalDateTime，避免同一条数据在不同时区入库后对不上 */
    private LocalDateTime toLocal(OffsetDateTime time) {
        return time == null ? null : time.withOffsetSameInstant(ZoneOffset.UTC).toLocalDateTime();
    }

    private String labelOfProblemType(String name) {
        try {
            return ProblemType.valueOf(name).getLabel();
        } catch (IllegalArgumentException | NullPointerException e) {
            return name;
        }
    }

    private String labelOfFixStatus(String name) {
        try {
            return FixStatus.valueOf(name).getLabel();
        } catch (IllegalArgumentException | NullPointerException e) {
            return name;
        }
    }

    private String labelOfLevel(String name) {
        try {
            return EvidenceLevel.valueOf(name).getLabel();
        } catch (IllegalArgumentException | NullPointerException e) {
            return name;
        }
    }

    private void fillEmpty(FetchResultVO result, long start) {
        result.setRepoCount(0);
        result.setIssueCount(0);
        result.setCommentCount(0);
        result.setPrCount(0);
        result.setCommitCount(0);
        result.setCaseCount(0);
        result.setEvidenceCount(0);
        result.setLevelDistribution(Map.of());
        result.setStatusDistribution(Map.of());
        result.setCasePerRepo(Map.of());
        result.setCostMs(System.currentTimeMillis() - start);
    }

    /** 一次执行的累计计数器。做成内部类而不是方法参数传来传去，纯粹是为了少写几个 out 参数 */
    private static final class Stat {
        int issues;
        int comments;
        int prs;
        int commits;
        int cases;
        int evidences;
        final Map<String, Integer> levels = new LinkedHashMap<>();
        final Map<String, Integer> statuses = new LinkedHashMap<>();
        final Map<String, Integer> casePerRepo = new LinkedHashMap<>();
    }
}
