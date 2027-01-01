package com.reporadar.modules.collect.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.reporadar.client.github.GitHubClient;
import com.reporadar.client.github.dto.GitHubRepoItem;
import com.reporadar.config.RadarProperties;
import com.reporadar.modules.collect.entity.RrGenerationTask;
import com.reporadar.modules.collect.entity.RrRepo;
import com.reporadar.modules.collect.entity.RrRepoCandidate;
import com.reporadar.modules.collect.entity.RrRepoDailySnapshot;
import com.reporadar.modules.collect.enums.CandidateSourceType;
import com.reporadar.modules.collect.mapper.RrGenerationTaskMapper;
import com.reporadar.modules.collect.mapper.RrRepoCandidateMapper;
import com.reporadar.modules.collect.mapper.RrRepoDailySnapshotMapper;
import com.reporadar.modules.collect.mapper.RrRepoMapper;
import com.reporadar.modules.collect.rule.CollectQueryPlanner;
import com.reporadar.modules.collect.rule.CollectQueryPlanner.QueryPlan;
import com.reporadar.modules.collect.rule.SnapshotBaseline;
import com.reporadar.modules.collect.service.CollectService;
import com.reporadar.modules.collect.vo.CandidateVO;
import com.reporadar.modules.collect.vo.CollectResultVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 采集服务实现（M1）。
 * <p>
 * 整体思路：拉候选 → 逐个落 仓库表 / 每日快照表 / 候选表 → 记任务状态。
 * 三个关键设计：
 * 1）幂等：每张表都有唯一键，重复跑只会更新，不会写脏数据；
 * 2）不用一个大事务包住整个方法：中间要调外部接口，事务开着会长时间占连接，
 *    每条记录的写入本身是原子的，失败重试靠唯一键兜底；
 * 3）失败要留痕：任务表的 FAILED + error_message 是排查入口。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CollectServiceImpl implements CollectService {

    /** 一条候选命中：原始数据 + 来源信息，避免处理过程中反复传三个参数 */
    private record CandidateHit(GitHubRepoItem repo, CandidateSourceType source, int rank, String keyword) {
    }

    /** 仓库写入结果：既要返回实体（拿自增 id），也要知道是新建还是更新 */
    private record UpsertResult(RrRepo repo, boolean created) {
    }

    private static final String TASK_TYPE = "FETCH_CANDIDATE";
    private static final String BIZ_TYPE = "DAILY_ISSUE";
    private static final String STATUS_RUNNING = "RUNNING";
    private static final String STATUS_SUCCESS = "SUCCESS";
    private static final String STATUS_FAILED = "FAILED";
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    private final GitHubClient gitHubClient;
    private final RadarProperties props;
    private final RrRepoMapper repoMapper;
    private final RrRepoCandidateMapper candidateMapper;
    private final RrRepoDailySnapshotMapper snapshotMapper;
    private final RrGenerationTaskMapper taskMapper;
    private final ObjectMapper objectMapper;

    /**
     * 方法加 synchronized：定时任务和手动触发可能撞在一起，同一份数据被两个线程同时写。
     * 只加 JVM 内锁是因为当前单实例部署；将来多实例要换成 Redis 分布式锁（SETNX + 过期时间）。
     * 不加 @Transactional 的原因见类注释。
     */
    @Override
    public synchronized CollectResultVO collectToday() {
        LocalDate today = LocalDate.now();
        long begin = System.currentTimeMillis();
        String traceId = "collect-" + today + "-" + System.currentTimeMillis();

        RrGenerationTask task = startTask(traceId);

        try {
            List<CandidateHit> hits = fetchCandidates(today);

            int repoCreated = 0;
            int repoUpdated = 0;
            int snapshotCreated = 0;
            int snapshotSkipped = 0;
            int candidateCreated = 0;

            for (CandidateHit hit : hits) {
                UpsertResult upsert = saveRepo(hit.repo());
                if (upsert.created()) {
                    repoCreated++;
                } else {
                    repoUpdated++;
                }

                if (saveSnapshot(upsert.repo(), hit.repo(), today)) {
                    snapshotCreated++;
                } else {
                    snapshotSkipped++;
                }

                if (saveCandidate(upsert.repo(), hit, today)) {
                    candidateCreated++;
                }
            }

            long cost = System.currentTimeMillis() - begin;
            finishTask(task, STATUS_SUCCESS, null);
            log.info("[{}] 采集完成，命中={}，新建仓库={}，更新仓库={}，新快照={}，跳过快照={}，新候选={}，耗时={}ms",
                    traceId, hits.size(), repoCreated, repoUpdated, snapshotCreated, snapshotSkipped, candidateCreated, cost);

            CollectResultVO vo = new CollectResultVO();
            vo.setDate(today);
            vo.setFetchedCount(hits.size());
            vo.setHandledCount(hits.size());
            vo.setRepoCreated(repoCreated);
            vo.setRepoUpdated(repoUpdated);
            vo.setSnapshotCreated(snapshotCreated);
            vo.setSnapshotSkipped(snapshotSkipped);
            vo.setCandidateCreated(candidateCreated);
            vo.setTaskId(task.getId());
            vo.setTraceId(traceId);
            vo.setCostMs(cost);
            return vo;

        } catch (RuntimeException e) {
            // 任何一步失败都要把任务标成 FAILED，否则任务表里会永远挂着 RUNNING
            finishTask(task, STATUS_FAILED, truncate(e.getMessage(), 1900));
            log.error("[{}] 采集失败", traceId, e);
            throw e;
        }
    }


    /**
     * 拉候选：分两条路，靠配置开关切换。
     * <p>
     * 为什么保留两套而不是直接替换：
     * 三档配额是新策略，线上表现（尤其是 GitHub 搜索在"当日创建"窗口下会不会一条都没有）
     * 得跑几天才看得准；留一条配置开关 {@code radar.collect.tri-tier-enabled=false} 就能秒回老逻辑，
     * 不需要回滚代码，也不会把已入库的数据搞乱（两套逻辑写的都是同一批表、同样的唯一键）。
     * <p>
     * 为什么是搜索而不是 Trending：GitHub Trending 没有官方 API，抓 HTML 既脆弱又违背"只读 API"的约定；
     * 用 search 的 created/pushed 语法能近似表达"近期冒头"和"近期活跃"两种信号。
     */
    private List<CandidateHit> fetchCandidates(LocalDate today) {
        if (!props.getCollect().isTriTierEnabled()) {
            return fetchLegacy(today);
        }
        return fetchTriTier(today);
    }

    /**
     * 老逻辑（原样保留）：两条渠道、各取 candidateSize/2，合并去重后截断。
     * <p>
     * 已知缺陷：近 30 天窗口每天只滑动一天、按 star 倒序取前 50，结果几乎是同一批仓库
     * （实测 4 天 201 条候选只对应 62 个不同仓库）。所以这段只作为"回退路径"存在，不再演进。
     */
    private List<CandidateHit> fetchLegacy(LocalDate today) {
        RadarProperties.Pipeline pipeline = props.getPipeline();
        int target = pipeline.getCandidateSize();
        int perQuery = Math.max(target / 2, 10);

        LocalDate newFrom = today.minusDays(pipeline.getCollectNewDays());
        LocalDate activeFrom = today.minusDays(pipeline.getCollectActiveDays());
        String newQuery = "created:>=" + newFrom + " fork:false";
        String activeQuery = "pushed:>" + activeFrom + " stars:>=" + pipeline.getMinStarActive() + " fork:false";

        Map<Long, CandidateHit> merged = new LinkedHashMap<>();
        collectInto(merged, newQuery, perQuery, Integer.MAX_VALUE);
        collectInto(merged, activeQuery, perQuery, Integer.MAX_VALUE);

        List<CandidateHit> result = truncate(merged, target);
        log.info("候选采集(LEGACY)：渠道A({})={}，渠道B({})={}，去重后={}，截断后={}",
                newQuery, perQuery, activeQuery, perQuery, merged.size(), result.size());
        return result;
    }

    /**
     * 新逻辑：三档配额（当日/最新新建 → 本周新建 → 活跃老项目）。
     * <p>
     * 与老逻辑的关键差别不是"多一条渠道"，而是**每档都有独立配额**：
     * 老逻辑里"新"和"活跃"各取一半，活跃渠道按 star 排序天然吸走名额，新项目只能捡剩下的；
     * 三档配额则保证新面孔有固定席位（默认 20 条）。
     */
    private List<CandidateHit> fetchTriTier(LocalDate today) {
        RadarProperties.Pipeline pipeline = props.getPipeline();
        RadarProperties.Collect cfg = props.getCollect();
        int target = pipeline.getCandidateSize();

        List<QueryPlan> plans = CollectQueryPlanner.triTier(
                today, cfg, pipeline.getMinStarActive(), target);

        Map<Long, CandidateHit> merged = new LinkedHashMap<>();
        // 按 NEW → WEEK → ACTIVE 的顺序合并：先到先得，最新的档位一定占到名额
        for (QueryPlan plan : plans) {
            int before = merged.size();
            if (plan.quota() > 0) {
                collectInto(merged, plan.query(), plan.quota(), plan.quota());
            }
            log.info("候选采集(TRI)：档位={} query=[{}] 允许={} 实际新增={} 池内={}",
                    plan.tier(), plan.query(), plan.quota(), merged.size() - before, merged.size());
        }

        List<CandidateHit> result = truncate(merged, target);
        log.info("候选采集(TRI)：去重后={}，截断后={}", merged.size(), result.size());
        return result;
    }

    /** 截断到目标数量；抽出来是因为两条路径都要用，且都在截断后打日志 */
    private List<CandidateHit> truncate(Map<Long, CandidateHit> merged, int target) {
        List<CandidateHit> result = new ArrayList<>(merged.values());
        if (result.size() > target) {
            result = new ArrayList<>(result.subList(0, target));
        }
        return result;
    }

    /**
     * 按单条 query 拉一次 GitHub 搜索结果，并入公共候选池 merged。
     *
     * @param merged   公共候选池（由 fetchCandidates 新建后逐渠道传入），key 为 github repo id；
     *                 各档位共用同一个 map，同一仓库只入池一次，先到先得
     * @param query    GitHub 搜索语法串，如 "created:>=2026-12-10 fork:false"，决定本渠道捞哪批仓库
     * @param perPage  本渠道单页拉取条数（请求 GitHub 时用）
     * @param maxAdd   本渠道最多允许新增几条（三档配额就靠这个参数落地；老逻辑传 Integer.MAX_VALUE 表示不限制）
     */
    private void collectInto(Map<Long, CandidateHit> merged, String query, int perPage, int maxAdd) {
        // 第一步：调 GitHub 搜索接口——按 query 过滤、按 stars 倒序，只取前 perPage 条
        List<GitHubRepoItem> items = gitHubClient.searchRepos(query, "stars", perPage);
        // 第二步：rank 计数器从 0 起，配合循环内"先自增再判断"，第一条命中就是第 1 名
        int rank = 0;
        int added = 0;
        for (GitHubRepoItem item : items) {
            // 排名自增放在跳过判断之前：被跳过的仓库也占名次，保持与 GitHub 返回顺序的真实对应
            rank++;
            // 第三步：两层过滤——
            //   ① id 为空说明返回数据异常，直接跳过，不要让脏数据进库；
            //   ② merged 已含同 id，说明另一个档位先发现了它，按先到先得丢弃本条
            if (item.getId() == null || merged.containsKey(item.getId())) {
                continue;
            }
            // 第四步：配额用完就停。不 break 掉整个循环，是为了让日志里的 rank 仍对应 GitHub 真实顺序
            if (added >= maxAdd) {
                continue;
            }
            // 第五步：组装一条候选命中（原始数据 + 来源 SEARCH + 本渠道站内排名 + 命中关键词），按 repo id 放入候选池
            merged.put(item.getId(), new CandidateHit(item, CandidateSourceType.SEARCH, rank, query));
            added++;
        }
    }

    /**
     * 写仓库表：存在则更新，不存在则插入。
     * <p>
     * 不做 INSERT ... ON DUPLICATE KEY UPDATE，是因为这里要拿到自增 id 去写快照和候选，
     * "先查再写"的逻辑更直白；并发撞唯一键时捕获异常重查一次即可。
     */
    private UpsertResult saveRepo(GitHubRepoItem item) {
        LocalDateTime now = LocalDateTime.now();
        RrRepo existing = repoMapper.selectByGithubRepoId(item.getId());

        if (existing == null) {
            RrRepo repo = new RrRepo();
            fillRepoFields(repo, item);
            repo.setFirstSeenAt(now);
            repo.setLastSeenAt(now);
            try {
                repoMapper.insertSelective(repo);
                return new UpsertResult(repo, true);
            } catch (DuplicateKeyException e) {
                log.warn("仓库 {} 插入撞唯一键，转为更新处理", item.getFullName());
                existing = repoMapper.selectByGithubRepoId(item.getId());
                if (existing == null) {
                    throw e;
                }
            }
        }

        fillRepoFields(existing, item);
        existing.setLastSeenAt(now);
        repoMapper.update(existing, true);
        return new UpsertResult(existing, false);
    }

    private void fillRepoFields(RrRepo repo, GitHubRepoItem item) {
        repo.setGithubRepoId(item.getId());
        repo.setFullName(item.getFullName());
        repo.setOwnerLogin(item.getOwner() == null ? null : item.getOwner().getLogin());
        repo.setRepoName(item.getName());
        repo.setHtmlUrl(item.getHtmlUrl());
        repo.setDescription(item.getDescription());
        repo.setHomepage(item.getHomepage());
        repo.setLanguage(item.getLanguage());
        repo.setLicenseKey(item.getLicense() == null ? null : item.getLicense().getKey());
        repo.setDefaultBranch(item.getDefaultBranch());
        repo.setIsFork(toFlag(item.getFork()));
        repo.setIsArchived(toFlag(item.getArchived()));
        repo.setIsDisabled(toFlag(item.getDisabled()));
        repo.setStarCount(nvl(item.getStargazersCount()));
        repo.setForkCount(nvl(item.getForksCount()));
        repo.setOpenIssueCount(nvl(item.getOpenIssuesCount()));
        repo.setPushedAt(toLocal(item.getPushedAt()));
        repo.setGithubCreatedAt(toLocal(item.getCreatedAt()));
        repo.setGithubUpdatedAt(toLocal(item.getUpdatedAt()));
    }

    /**
     * 写当日快照。
     *
     * @return true 表示新建，false 表示当天已有（幂等跳过）
     */
    private boolean saveSnapshot(RrRepo repo, GitHubRepoItem item, LocalDate today) {
        if (snapshotMapper.selectByRepoAndDate(repo.getId(), today) != null) {
            return false;
        }

        RrRepoDailySnapshot snapshot = new RrRepoDailySnapshot();
        snapshot.setRepoId(repo.getId());
        snapshot.setSnapshotDate(today);
        snapshot.setStarCount(nvl(item.getStargazersCount()));
        snapshot.setForkCount(nvl(item.getForksCount()));
        snapshot.setOpenIssueCount(nvl(item.getOpenIssuesCount()));
        snapshot.setPushedAt(toLocal(item.getPushedAt()));
        snapshot.setRawPayload(toJson(item));

        // 增量就地算：快照写入时历史数据刚好在手边，后面回算要再扫一遍表
        RrRepoDailySnapshot yesterday = snapshotMapper.selectByRepoAndDate(repo.getId(), today.minusDays(1));
        if (yesterday != null) {
            snapshot.setStarIncrement1d(snapshot.getStarCount() - nvl(yesterday.getStarCount()));
        }

        // 7 日增量：先认正好 7 天前那一天（最准），
        // 没有就退到"7 天前之前最近的一条"，再没有就退到"7 天之内最早的一条"，
        // 拿到实际跨度后按天折算成 7 天口径 —— 只认 -7 精确匹配会让漏跑一天的后果放大成"全站热度归零"
        LocalDate target = today.minusDays(SnapshotBaseline.WINDOW_DAYS);
        RrRepoDailySnapshot base = snapshotMapper.selectByRepoAndDate(repo.getId(), target);
        String baseHow = "精确 7 天前";
        if (base == null) {
            base = snapshotMapper.selectNearestBefore(repo.getId(), target);
            baseHow = "退到 7 天前之前的最近一条";
        }
        if (base == null) {
            base = snapshotMapper.selectEarliestAfter(repo.getId(), target, today);
            baseHow = "历史不足 7 天，用区间内最早一条";
        }
        if (base != null) {
            int span = (int) ChronoUnit.DAYS.between(base.getSnapshotDate(), today);
            Integer inc7 = SnapshotBaseline.estimate7d(nvl(snapshot.getStarCount()),
                    base.getStarCount(), span);
            if (inc7 != null) {
                snapshot.setStarIncrement7d(inc7);
                snapshot.setForkIncrement7d(SnapshotBaseline.estimate7d(
                        nvl(snapshot.getForkCount()), base.getForkCount(), span));
                if (span != SnapshotBaseline.WINDOW_DAYS) {
                    log.debug("仓库 {} 的 7 日增量按 {} 天折算（基线 {}，{}）",
                            repo.getFullName(), span, base.getSnapshotDate(), baseHow);
                }
            } else {
                // 跨度为 2 天或 40 天这种：折算出来会误导，宁可留 0，并把原因写在日志里
                log.warn("仓库 {} 的 7 日增量基线跨度 {} 天（基线 {}，{}）不可折算，本次按 0 计",
                        repo.getFullName(), span, base.getSnapshotDate(), baseHow);
            }
        }
        // 连基线都没有时再看一眼仓库年龄：建成不满 7 天的仓库，它攒的星全在窗口内，
        // 累计 star 本身就是 7 日增量（新项目观察站里这批恰恰是最该上榜的）
        if (snapshot.getStarIncrement7d() == null || snapshot.getStarIncrement7d() == 0) {
            LocalDate created = repo.getGithubCreatedAt() == null
                    ? null : repo.getGithubCreatedAt().toLocalDate();
            Integer inc7New = SnapshotBaseline.newborn(nvl(snapshot.getStarCount()), created, today);
            if (inc7New != null && inc7New > nvl(snapshot.getStarIncrement7d())) {
                snapshot.setStarIncrement7d(inc7New);
                snapshot.setForkIncrement7d(nvl(snapshot.getForkCount()));
                log.debug("仓库 {} 创建于 {}（不足 7 天），7 日增量按累计 star {} 计",
                        repo.getFullName(), created, inc7New);
            }
        }

        try {
            snapshotMapper.insertSelective(snapshot);
            return true;
        } catch (DuplicateKeyException e) {
            log.warn("仓库 {} 的 {} 快照已存在，跳过", repo.getFullName(), today);
            return false;
        }
    }

    /**
     * 写候选记录。
     *
     * @return true 表示新建，false 表示当天已有
     */
    private boolean saveCandidate(RrRepo repo, CandidateHit hit, LocalDate today) {
        if (candidateMapper.selectByRepoAndDate(repo.getId(), today) != null) {
            return false;
        }

        RrRepoCandidate candidate = new RrRepoCandidate();
        candidate.setRepoId(repo.getId());
        candidate.setCandidateDate(today);
        candidate.setSourceType(hit.source().name());
        candidate.setSourceRank(hit.rank());
        candidate.setSourceKeyword(hit.keyword());
        candidate.setRawPayload(toJson(hit.repo()));

        try {
            candidateMapper.insertSelective(candidate);
            return true;
        } catch (DuplicateKeyException e) {
            return false;
        }
    }

    /** 落一条 RUNNING 状态的任务记录，作为整次采集的可观测入口 */
    private RrGenerationTask startTask(String traceId) {
        RrGenerationTask task = new RrGenerationTask();
        task.setTaskType(TASK_TYPE);
        task.setBizType(BIZ_TYPE);
        task.setTaskStatus(STATUS_RUNNING);
        task.setPriority(100);
        task.setRetryCount(0);
        task.setMaxRetry(props.getGithub().getMaxRetry());
        task.setStartTime(LocalDateTime.now());
        task.setTraceId(traceId);
        taskMapper.insertSelective(task);
        return task;
    }

    /** 收尾任务状态。update(entity, true) 只更新非 null 字段，不会把 createTime 覆盖成 null */
    private void finishTask(RrGenerationTask task, String status, String errorMessage) {
        task.setTaskStatus(status);
        task.setFinishTime(LocalDateTime.now());
        task.setErrorMessage(errorMessage);
        taskMapper.update(task, true);
    }

    /** Boolean 转 0/1，null 统一当 0，避免数据库里出现 null 与 0 两种"否" */
    private Integer toFlag(Boolean value) {
        return Boolean.TRUE.equals(value) ? 1 : 0;
    }

    /** Integer 拆箱防护，GitHub 字段理论上不会缺，缺了当 0 处理 */
    private Integer nvl(Integer value) {
        return value == null ? 0 : value;
    }

    /** GitHub 用 UTC 时间，统一转成东八区，避免后面按日期统计时跨天 */
    private LocalDateTime toLocal(OffsetDateTime time) {
        return time == null ? null : time.atZoneSameInstant(ZONE).toLocalDateTime();
    }

    /** 原始 JSON 落库；序列化失败不阻断主流程，只丢 raw_payload */
    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            log.warn("序列化失败，raw_payload 置空：{}", e.getMessage());
            return null;
        }
    }

    /** 错误信息截断到列宽内，避免 MySQL 报 Data too long 把真实错误盖掉 */
    private String truncate(String text, int maxLength) {
        if (text == null) {
            return null;
        }
        return text.length() <= maxLength ? text : text.substring(0, maxLength);
    }


    @Override
    public List<CandidateVO> listCandidates(LocalDate date) {
        return candidateMapper.selectCandidateViewByDate(date);
    }
}