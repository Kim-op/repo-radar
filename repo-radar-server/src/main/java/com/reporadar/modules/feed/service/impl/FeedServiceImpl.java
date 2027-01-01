package com.reporadar.modules.feed.service.impl;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.reporadar.common.exception.BusinessException;
import com.reporadar.common.exception.ErrorCode;
import com.reporadar.config.RadarProperties;
import com.reporadar.modules.article.entity.RrDailyIssue;
import com.reporadar.modules.collect.entity.RrRepo;
import com.reporadar.modules.feed.mapper.FeedMapper;
import com.reporadar.modules.feed.service.FeedService;
import com.reporadar.modules.feed.vo.DailyFeedVO;
import com.reporadar.modules.feed.vo.FeedItemVO;
import com.reporadar.modules.feed.vo.RepoFeedDetailVO;
import com.reporadar.modules.feed.vo.StarPointVO;
import com.reporadar.modules.issuecase.service.IssueCaseService;
import com.reporadar.modules.score.entity.RrRepoScore;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * @author : Cammy.Wu
 * Description : 
 */

/**
 * 推文流服务实现（M6）。
 * <p>
 * 这一层只做三件事：查、拼、翻中文。
 * 业务判断（发布没发布、审没审过）已经压进 Mapper 的 SQL 条件里，
 * 所以这里没有 if-else 式的状态机，读起来应当是一条直线。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FeedServiceImpl implements FeedService {

    /**
     * 枚举到中文的映射放这里而不是建枚举类，理由：
     * 这两个枚举是 M4 的 Prompt 约定（QUICK_READ / JUNIOR 这种大写值直接落库），
     * 翻译成中文纯粹是展示层的事，建枚举反而让 M4/M6 双份维护。
     * 万一模型给了新值，Map.get 返回 null，前端会退化成显示原始值，不会崩。
     */
    private static final Map<String, String> LEARNING_LABEL = Map.of(
            "QUICK_READ", "快速浏览",
            "CAREFUL_READ", "值得细读",
            "SOURCE_READ", "需要读源码");

    private static final Map<String, String> SUITABLE_LABEL = Map.of(
            "JUNIOR", "初级",
            "MIDDLE", "中级",
            "SENIOR", "高级");

    private final FeedMapper feedMapper;
    private final IssueCaseService issueCaseService;
    /** 用来解析 highlights_json；Spring Boot 已自动配置这个 Bean，直接注入即可 */
    private final ObjectMapper objectMapper;
    /** 速读开关（radar.article.quick-read-enabled）：关掉后返回空数组，前端整块不渲染 */
    private final RadarProperties props;

    @Override
    public List<LocalDate> dates() {
        return feedMapper.selectPublishedDates();
    }

    @Override
    public DailyFeedVO daily(LocalDate date) {
        DailyFeedVO vo = new DailyFeedVO();
        LocalDate target = date;

        // 不传日期 = 看最新一期：日期列表本身就是 PUBLISHED 倒序，取第一个即可
        if (target == null) {
            List<LocalDate> published = dates();
            if (published.isEmpty()) {
                vo.setItems(List.of());
                vo.setItemCount(0);
                vo.setEmptyReason("还没有发布过任何一期，先到审核后台生成并发布");
                return vo;
            }
            target = published.get(0);
        }
        vo.setDate(target);

        RrDailyIssue issue = feedMapper.selectPublishedIssue(target);
        if (issue == null) {
            // 这一天没有刊期，或者还是 DRAFT：对读者来说都是"没有内容"，不是错误
            vo.setItems(List.of());
            vo.setItemCount(0);
            vo.setEmptyReason(target + " 这一期还没有发布");
            return vo;
        }

        vo.setTitle(issue.getTitle());
        vo.setSubtitle(issue.getSubtitle());
        vo.setPublishStatus(issue.getPublishStatus());
        vo.setPublishedAt(issue.getPublishedAt());

        Map<Long, FeedMapper.RepoCaseStat> stats = caseStats();
        List<FeedMapper.FeedRow> rows = feedMapper.selectFeedRows(target);
        List<FeedItemVO> items = rows.stream()
                .map(row -> toItem(row, stats.get(row.getRepoId())))
                .toList();
        vo.setItems(items);
        vo.setItemCount(items.size());
        if (items.isEmpty()) {
            vo.setEmptyReason("这一期已发布，但里面没有通过审核的项目卡");
        }

        log.info("推文流读取 {}：{} 条项目卡", target, items.size());
        return vo;
    }

    @Override
    public RepoFeedDetailVO repoDetail(Long repoId, LocalDate date) {
        RrRepo repo = feedMapper.selectRepoById(repoId);
        if (repo == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "仓库不存在：" + repoId);
        }

        // 不传日期时取"这个仓库最近一次上刊"的那天，用户从收藏/历史点进来才看得见内容
        LocalDate target = date != null ? date : feedMapper.selectLatestIssueDateOfRepo(repoId);

        RepoFeedDetailVO vo = new RepoFeedDetailVO();
        vo.setRepoId(repo.getId());
        vo.setRepoFullName(repo.getFullName());
        vo.setRepoHtmlUrl(repo.getHtmlUrl());
        vo.setDescription(repo.getDescription());
        vo.setLanguage(repo.getLanguage());
        vo.setLicenseKey(repo.getLicenseKey());
        vo.setStarCount(repo.getStarCount());
        vo.setForkCount(repo.getForkCount());
        vo.setOpenIssueCount(repo.getOpenIssueCount());
        vo.setPushedAt(repo.getPushedAt());
        fillStarTrend(vo, repoId);

        if (target == null) {
            // 这个仓库一次都没上过刊期：详情能看仓库本身，但卡片和案例都是空的
            vo.setCases(List.of());
            return vo;
        }

        vo.setScoreDate(target);
        RrRepoScore score = feedMapper.selectScoreOfDate(repoId, target);
        if (score != null) {
            vo.setTotalScore(score.getTotalScore());
            vo.setSelected(score.getSelected());
        }

        FeedMapper.FeedRow row = feedMapper.selectFeedRowOfRepo(target, repoId);
        if (row != null) {
            vo.setArticle(toItem(row, caseStats().get(repoId)));
        }

        // 案例走 M5 的查询接口：它的过滤口径（当日入选仓库 + 规则版本）已经验证过，
        // M6 再写一份"按仓库查案例"的 SQL 只会多出一套可能不一致的口径
        vo.setCases(issueCaseService.cases(target, repoId));
        log.info("项目详情 {} @{}：卡片={}，案例={}", repo.getFullName(), target,
                vo.getArticle() != null, vo.getCases().size());
        return vo;
    }

    /**
     * 填星标趋势：把快照表里"最近 30 条"按日期升序排好塞进 VO。
     * <p>
     * 三处细节：
     * 1) Mapper 是 DESC 取的（要最近的，不是最早的），所以这里反转一次；
     * 2) 一个仓库一次都没被采集过时给空列表，而不是 null —— 前端据此判断"画不了线"；
     * 3) 7 日增量取最新那条的 star_increment_7d，它由 M1 采集时跟 7 天前的快照比出来，
     *    前端拿它做副标题（"近 7 日 +4,914"），不用自己再算一遍。
     */
    private void fillStarTrend(RepoFeedDetailVO vo, Long repoId) {
        List<FeedMapper.StarPointRow> rows = feedMapper.selectStarSnapshots(repoId);
        List<StarPointVO> trend = new ArrayList<>(rows.size());
        // 反转：rows 是日期倒序，图表要时间从左到右
        for (int i = rows.size() - 1; i >= 0; i--) {
            FeedMapper.StarPointRow row = rows.get(i);
            StarPointVO point = new StarPointVO();
            point.setDate(row.getSnapshotDate());
            point.setStarCount(row.getStarCount());
            point.setIncrement1d(row.getStarIncrement1d());
            trend.add(point);
        }
        vo.setStarTrend(trend);
        vo.setStarIncrement7d(rows.isEmpty() ? 0 : rows.get(0).getStarIncrement7d());
    }

    /** 案例统计一次性查全表再按 repoId 取，避免 10 个卡片发 10 次 COUNT 查询 */
    private Map<Long, FeedMapper.RepoCaseStat> caseStats() {
        Map<Long, FeedMapper.RepoCaseStat> map = new HashMap<>();
        for (FeedMapper.RepoCaseStat stat : feedMapper.selectCaseStats()) {
            map.put(stat.getRepoId(), stat);
        }
        return map;
    }

    /** 行 → 卡片 VO：唯一有逻辑的地方是 highlights 的 JSON 解析和两个枚举的翻译 */
    private FeedItemVO toItem(FeedMapper.FeedRow row, FeedMapper.RepoCaseStat stat) {
        FeedItemVO item = new FeedItemVO();
        item.setArticleId(row.getId());
        item.setDailyIssueItemId(row.getDailyIssueItemId());
        item.setItemOrder(row.getItemOrder());
        item.setRepoId(row.getRepoId());
        item.setRepoFullName(row.getRepoFullName());
        item.setRepoHtmlUrl(row.getRepoHtmlUrl());
        item.setRepoLanguage(row.getRepoLanguage());
        item.setStarCount(row.getStarCount());
        item.setTotalScore(row.getTotalScore());

        item.setTitle(row.getTitle());
        item.setOneLineIntro(row.getOneLineIntro());
        item.setHighlights(parseHighlights(row.getHighlightsJson()));
        // 速读：与 highlights 同一套容错，解析不出来就当没有（前端不渲染）；开关关掉也返回空
        item.setQuickRead(props.getArticle().isQuickReadEnabled()
                ? parseHighlights(row.getQuickReadJson())
                : List.of());

        item.setLearningLevel(row.getLearningLevel());
        item.setLearningLevelLabel(LEARNING_LABEL.get(row.getLearningLevel()));
        item.setSuitableLevel(row.getSuitableLevel());
        item.setSuitableLevelLabel(SUITABLE_LABEL.get(row.getSuitableLevel()));

        item.setEstimatedTime(row.getEstimatedTime());
        item.setPrerequisites(row.getPrerequisites());

        if (stat != null) {
            item.setCaseCount(stat.getCaseCount() == null ? 0 : stat.getCaseCount());
            item.setStrongCaseCount(stat.getStrongCount() == null ? 0 : stat.getStrongCount());
        }
        return item;
    }

    /**
     * highlights_json → List&lt;String&gt;。
     * <p>
     * 解析失败不抛异常：卡片其它字段都是好的，为了一个亮点数组把整页打成 500 不值得。
     * 记一条 WARN 让日志能查到是哪张卡写坏了。
     */
    private List<String> parseHighlights(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<String>>() {
            });
        } catch (Exception e) {
            log.warn("highlights_json 解析失败，按空数组返回：{}", e.getMessage());
            return List.of();
        }
    }
}
