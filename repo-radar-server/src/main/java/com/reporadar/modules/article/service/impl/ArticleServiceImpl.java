package com.reporadar.modules.article.service.impl;

import com.reporadar.common.exception.BusinessException;
import com.reporadar.common.exception.ErrorCode;
import com.reporadar.config.RadarProperties;
import com.reporadar.modules.article.dto.CriticVerdict;
import com.reporadar.modules.article.dto.WriterArticle;
import com.reporadar.modules.article.entity.RrDailyIssue;
import com.reporadar.modules.article.entity.RrDailyIssueItem;
import com.reporadar.modules.article.entity.RrRepoArticle;
import com.reporadar.modules.article.llm.LlmGateway;
import com.reporadar.modules.article.mapper.RrDailyIssueItemMapper;
import com.reporadar.modules.article.mapper.RrDailyIssueMapper;
import com.reporadar.modules.article.mapper.RrRepoArticleMapper;
import com.reporadar.modules.article.rule.ArticleEvidenceBuilder;
import com.reporadar.modules.article.rule.ArticleJsonParser;
import com.reporadar.modules.article.rule.PromptTemplates;
import com.reporadar.modules.article.service.ArticleService;
import com.reporadar.modules.article.vo.ArticleVO;
import com.reporadar.modules.article.vo.GenerateResultVO;
import com.reporadar.modules.collect.entity.RrRepo;
import com.reporadar.modules.collect.mapper.RrRepoMapper;
import com.reporadar.modules.issuecase.mapper.RrIssueCaseMapper;
import com.reporadar.modules.issuecase.vo.CaseVO;
import com.reporadar.modules.score.entity.RrRepoScore;
import com.reporadar.modules.score.mapper.RrRepoScoreMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * @author : Cammy.Wu
 * Description : 
 */

/**
 * 项目卡生成服务实现（M4）。
 * <p>
 * 编排流程（每个入选仓库一条线）：
 * <pre>
 *   确保当日刊期骨架（rr_daily_issue + rr_daily_issue_item）
 *     → 组装证据包（仓库事实 + M3 评分 + M5 案例）
 *     → Writer 生成 JSON 项目卡
 *     → Critic 对照证据复核
 *     → 不通过则带意见让 Writer 重写（最多 reviseRounds 轮），再复核
 *     → 落 rr_repo_article：APPROVED / REJECTED，M4 永不 PUBLISHED
 * </pre>
 * 设计要点：
 * 1. synchronized：一轮会串行调十几次模型，并发会放大限流和日志交错；单机原型不需要并发。
 * 2. 单仓库 try/catch：一个仓库模型超时或 JSON 解析失败，不影响其他仓库，失败体现在返回的 items 里。
 * 3. 幂等：刊期/项目行按唯一键复用；卡片已存在且 force=false 时跳过，不重复烧 token。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ArticleServiceImpl implements ArticleService {

    private final RrRepoMapper repoMapper;
    private final RrRepoScoreMapper scoreMapper;
    private final RrIssueCaseMapper caseMapper;
    private final RrDailyIssueMapper issueMapper;
    private final RrDailyIssueItemMapper itemMapper;
    private final RrRepoArticleMapper articleMapper;
    private final LlmGateway llmGateway;
    private final ArticleEvidenceBuilder evidenceBuilder;
    private final RadarProperties props;

    @Override
    public synchronized GenerateResultVO generate(LocalDate date, boolean force, Long repoId) {
        long start = System.currentTimeMillis();
        LocalDate target = date == null ? LocalDate.now() : date;
        RadarProperties.Article cfg = props.getArticle();

        GenerateResultVO result = new GenerateResultVO();
        result.setDate(target);
        result.setWriterPromptVersion(PromptTemplates.WRITER_VERSION);
        result.setCriticPromptVersion(PromptTemplates.CRITIC_VERSION);
        result.setWriterModel(props.getLlm().getModel());
        result.setCriticModel(props.getLlm().getModel());

        // 输入口径和 M5 完全一致：M3 当天 selected=1 的仓库，顺序就是总分倒序
        List<RrRepo> repos = repoMapper.selectSelectedByDate(target, props.getScore().getRuleVersion());
        // 单仓库灰度：repoId 非空时只保留它（用于首次联调，避免一上来烧十家的 token）
        if (repoId != null) {
            repos = repos.stream().filter(r -> repoId.equals(r.getId())).toList();
        }
        if (repos.isEmpty()) {
            log.warn("{} 没有入选仓库，无法生成项目卡，请先跑 M3 评分", target);
            result.setCostMs(System.currentTimeMillis() - start);
            return result;
        }

        // ① 确保当日刊期骨架（M6 会接管刊期的展示与发布，这里只保证外键成立）
        RrDailyIssue issue = ensureDailyIssue(target);
        result.setDailyIssueId(issue.getId());

        int order = 0;
        for (RrRepo repo : repos) {
            order++;
            GenerateResultVO.ItemResult itemResult = new GenerateResultVO.ItemResult();
            itemResult.setRepoId(repo.getId());
            itemResult.setRepoFullName(repo.getFullName());
            itemResult.setItemOrder(order);

            try {
                processOne(repo, target, issue.getId(), order, force, cfg, itemResult, result);
            } catch (Exception e) {
                // 单仓库失败不拖垮整轮：模型超时、JSON 解析失败等都在这里收口
                log.error("项目卡生成失败 repo={}：{}", repo.getFullName(), e.getMessage(), e);
                itemResult.setStatus("FAILED");
                itemResult.setRejectReason(abbreviate(e.getMessage(), 900));
                result.setFailedCount(result.getFailedCount() + 1);
            }
            result.getItems().add(itemResult);
        }

        result.setItemCount(repos.size());
        result.setArticleCount(result.getApprovedCount() + result.getRejectedCount());
        result.setCostMs(System.currentTimeMillis() - start);
        log.info("{} 项目卡生成完成：共 {}，通过 {}，打回 {}，跳过 {}，失败 {}，token {}，耗时 {}ms",
                target, result.getItemCount(), result.getApprovedCount(), result.getRejectedCount(),
                result.getSkippedCount(), result.getFailedCount(), result.getTotalTokens(), result.getCostMs());
        return result;
    }

    // ===================== 单仓库流水线 =====================

    private void processOne(RrRepo repo, LocalDate date, Long dailyIssueId, int order,
                            boolean force, RadarProperties.Article cfg,
                            GenerateResultVO.ItemResult itemResult, GenerateResultVO result) {
        // ② 刊期项目行：uk_daily_repo 保证幂等，score_id 钉死数据快照
        RrRepoScore score = scoreMapper.selectByRepoDateVersion(
                repo.getId(), date, props.getScore().getRuleVersion());
        RrDailyIssueItem item = itemMapper.selectByIssueAndRepo(dailyIssueId, repo.getId());
        if (item == null) {
            item = new RrDailyIssueItem();
            item.setDailyIssueId(dailyIssueId);
            item.setRepoId(repo.getId());
            item.setScoreId(score == null ? null : score.getId());
            item.setItemOrder(order);
            itemMapper.insertSelective(item);
        } else {
            item.setScoreId(score == null ? null : score.getId());
            item.setItemOrder(order);
            itemMapper.update(item, false);
        }

        // ③ 已有卡片：非强制重跑直接跳过，不重复烧 token
        RrRepoArticle existing = articleMapper.selectByDailyItemId(item.getId());
        if (existing != null && !force) {
            itemResult.setStatus("SKIPPED");
            itemResult.setTitle(existing.getTitle());
            itemResult.setReviewStatus(existing.getReviewStatus());
            result.setSkippedCount(result.getSkippedCount() + 1);
            return;
        }

        // ④ 组装证据包：M5 案例按仓库查（selectByRepoIds 内部 JOIN 出 CaseVO）
        List<CaseVO> cases = caseMapper.selectByRepoIds(List.of(repo.getId()));
        String evidencePack = evidenceBuilder.build(repo, score, cases, cfg);

        String traceId = "ART-" + date + "-" + repo.getId() + "-"
                + UUID.randomUUID().toString().replace("-", "").substring(0, 8);

        // ⑤ Writer 首写
        long itemStart = System.currentTimeMillis();
        int callCount = 0;
        int itemTokens = 0;
        int itemPromptTokens = 0;
        int itemCompletionTokens = 0;
        String writerModel = props.getLlm().getModel();
        String criticModel = props.getLlm().getModel();

        LlmGateway.ChatResult writerResult = llmGateway.chat(
                "WRITER", PromptTemplates.WRITER_VERSION, traceId,
                PromptTemplates.writerSystem(), PromptTemplates.writerUser(evidencePack, null));
        callCount++;
        itemTokens += nz(writerResult.totalTokens());
        itemPromptTokens += nz(writerResult.promptTokens());
        itemCompletionTokens += nz(writerResult.completionTokens());
        writerModel = writerResult.modelName();
        WriterArticle writer = ArticleJsonParser.parseWriter(writerResult.text());
        String writerRaw = writerResult.text();

        // ⑥ Critic 复核
        LlmGateway.ChatResult criticResult = llmGateway.chat(
                "CRITIC", PromptTemplates.CRITIC_VERSION, traceId,
                PromptTemplates.criticSystem(), PromptTemplates.criticUser(evidencePack, writerRaw));
        callCount++;
        itemTokens += nz(criticResult.totalTokens());
        itemPromptTokens += nz(criticResult.promptTokens());
        itemCompletionTokens += nz(criticResult.completionTokens());
        criticModel = criticResult.modelName();
        CriticVerdict verdict = ArticleJsonParser.parseCritic(criticResult.text());

        // ⑦ 打回重写：带 Critic 意见让 Writer 改，再复核；轮数由 radar.article.revise-rounds 控制
        int round = 0;
        while (!Boolean.TRUE.equals(verdict.getApproved()) && round < cfg.getReviseRounds()) {
            round++;
            String note = buildRevisionNote(verdict);
            LlmGateway.ChatResult reviseResult = llmGateway.chat(
                    "WRITER", PromptTemplates.WRITER_VERSION, traceId,
                    PromptTemplates.writerSystem(), PromptTemplates.writerUser(evidencePack, note));
            callCount++;
            itemTokens += nz(reviseResult.totalTokens());
            itemPromptTokens += nz(reviseResult.promptTokens());
            itemCompletionTokens += nz(reviseResult.completionTokens());
            writerModel = reviseResult.modelName();
            writer = ArticleJsonParser.parseWriter(reviseResult.text());
            writerRaw = reviseResult.text();

            LlmGateway.ChatResult reCritic = llmGateway.chat(
                    "CRITIC", PromptTemplates.CRITIC_VERSION, traceId,
                    PromptTemplates.criticSystem(), PromptTemplates.criticUser(evidencePack, writerRaw));
            callCount++;
            itemTokens += nz(reCritic.totalTokens());
            itemPromptTokens += nz(reCritic.promptTokens());
            itemCompletionTokens += nz(reCritic.completionTokens());
            criticModel = reCritic.modelName();
            verdict = ArticleJsonParser.parseCritic(reCritic.text());
        }

        boolean approved = Boolean.TRUE.equals(verdict.getApproved());
        String rejectReason = approved ? null : buildRejectReason(verdict);

        // ⑧ 落库（insert 或 update；M4 不写 published_at，也绝不写 PUBLISHED）
        RrRepoArticle article = existing != null ? existing : new RrRepoArticle();
        article.setDailyIssueItemId(item.getId());
        article.setRepoId(repo.getId());
        article.setTitle(clip(writer.getTitle(), 500));
        article.setOneLineIntro(clip(writer.getOneLineIntro(), 1000));
        article.setProblemSolved(writer.getProblemSolved());
        article.setHighlightsJson(ArticleJsonParser.toHighlightsJson(writer.getHighlights()));
        // 速读三条：开关关掉就落 null（读接口也会滤掉），库里旧值不动；
        // 少于 2 条视为模型没按要求给，同样落 null —— 宁可不显示，也不把半句话当速读
        List<String> quickRead = cfg.isQuickReadEnabled()
                ? ArticleJsonParser.cleanQuickRead(writer.getQuickRead())
                : List.of();
        article.setQuickReadJson(quickRead.isEmpty() ? null : ArticleJsonParser.toJsonArray(quickRead));
        article.setLearningLevel(normalizeEnum(writer.getLearningLevel(),
                List.of("QUICK_READ", "CAREFUL_READ", "SOURCE_READ"), "CAREFUL_READ"));
        article.setSuitableLevel(normalizeEnum(writer.getSuitableLevel(),
                List.of("JUNIOR", "MIDDLE", "SENIOR"), "MIDDLE"));
        article.setEstimatedTime(clip(writer.getEstimatedTime(), 64));
        article.setPrerequisites(clip(writer.getPrerequisites(), 1000));
        article.setCautionText(writer.getCautionText());
        article.setWriterPromptVersion(PromptTemplates.WRITER_VERSION);
        article.setWriterModelVersion(writerModel);
        article.setCriticPromptVersion(PromptTemplates.CRITIC_VERSION);
        article.setCriticModelVersion(criticModel);
        article.setReviewStatus(approved ? "APPROVED" : "REJECTED");
        article.setRejectReason(rejectReason);
        // publishedAt 显式保持 null：M4 阶段没有任何发布动作；update 时实体来自库，原值也是 null
        if (article.getPublishedAt() == null) {
            article.setPublishedAt(null);
        }
        if (existing == null) {
            articleMapper.insertSelective(article);
        } else {
            articleMapper.update(article, false);
        }

        // ⑨ 汇总到返回体
        itemResult.setStatus(approved ? "APPROVED" : "REJECTED");
        itemResult.setTitle(article.getTitle());
        itemResult.setReviewStatus(article.getReviewStatus());
        itemResult.setRejectReason(rejectReason);
        itemResult.setCallCount(callCount);
        itemResult.setTotalTokens(itemTokens);
        itemResult.setCostMs(System.currentTimeMillis() - itemStart);

        result.setTotalPromptTokens(result.getTotalPromptTokens() + itemPromptTokens);
        result.setTotalCompletionTokens(result.getTotalCompletionTokens() + itemCompletionTokens);
        result.setTotalTokens(result.getTotalTokens() + itemTokens);
        if (approved) {
            result.setApprovedCount(result.getApprovedCount() + 1);
        } else {
            result.setRejectedCount(result.getRejectedCount() + 1);
        }
    }

    // ===================== 查询 =====================

    @Override
    public List<ArticleVO> listByDate(LocalDate date) {
        LocalDate target = date == null ? LocalDate.now() : date;
        RrDailyIssue issue = issueMapper.selectByDate(target);
        if (issue == null) {
            return List.of();
        }
        List<RrRepoArticleMapper.ArticleListRow> rows = articleMapper.selectListByDate(target);
        List<ArticleVO> list = new ArrayList<>();
        for (RrRepoArticleMapper.ArticleListRow row : rows) {
            list.add(toVO(row, false));
        }
        return list;
    }

    @Override
    public ArticleVO detail(Long articleId) {
        RrRepoArticle article = articleMapper.selectOneById(articleId);
        if (article == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "项目卡不存在：" + articleId);
        }
        ArticleVO vo = toVO(article, true);
        // 详情页要能看到"这张卡依据了哪些 M5 案例"，把证据来源一并返回
        List<CaseVO> cases = caseMapper.selectByRepoIds(List.of(article.getRepoId()));
        vo.setCases(new ArrayList<>(cases));
        return vo;
    }

    // ===================== 小工具 =====================

    private ArticleVO toVO(RrRepoArticle article, boolean withCases) {
        ArticleVO vo = new ArticleVO();
        BeanUtils.copyProperties(article, vo);
        vo.setHighlights(ArticleJsonParser.readHighlights(article.getHighlightsJson()));
        // 速读：老卡为 null → 返回空列表，前端按"没有就不渲染"处理，不补默认文案。
        // 开关关掉时同样返回空列表：这样"关开关即回到卡片只有一句话"是一条可验证的回滚路径，库里的值保留
        vo.setQuickRead(props.getArticle().isQuickReadEnabled()
                ? ArticleJsonParser.readStringList(article.getQuickReadJson())
                : List.of());
        if (article instanceof RrRepoArticleMapper.ArticleListRow row) {
            vo.setRepoFullName(row.getRepoFullName());
            vo.setRepoLanguage(row.getRepoLanguage());
            vo.setStarCount(row.getStarCount());
            vo.setIssueDate(row.getIssueDate());
        }
        return vo;
    }

    /** 确保当天刊期存在：没有就建 DRAFT 骨架，M6 再完善标题/副标题/发布 */
    private RrDailyIssue ensureDailyIssue(LocalDate date) {
        RrDailyIssue issue = issueMapper.selectByDate(date);
        if (issue != null) {
            return issue;
        }
        issue = new RrDailyIssue();
        issue.setIssueDate(date);
        issue.setTitle("RepoRadar 每日观察 · " + date);
        issue.setSubtitle("M4 自动生成刊期骨架，M6 完善展示");
        issue.setPublishStatus("DRAFT");
        issueMapper.insertSelective(issue);
        return issue;
    }

    private String buildRevisionNote(CriticVerdict verdict) {
        StringBuilder sb = new StringBuilder();
        if (verdict.getRejectReason() != null && !verdict.getRejectReason().isBlank()) {
            sb.append("总评：").append(verdict.getRejectReason()).append('\n');
        }
        if (verdict.getIssues() != null && !verdict.getIssues().isEmpty()) {
            sb.append("必须逐条修改：\n");
            int i = 1;
            for (String issue : verdict.getIssues()) {
                sb.append(i++).append(". ").append(issue).append('\n');
            }
        }
        return sb.toString();
    }

    private String buildRejectReason(CriticVerdict verdict) {
        String reason = verdict.getRejectReason();
        if ((reason == null || reason.isBlank()) && verdict.getIssues() != null && !verdict.getIssues().isEmpty()) {
            reason = String.join("；", verdict.getIssues());
        }
        return clip(reason == null ? "Critic 复核未通过" : reason, 1000);
    }

    /** 模型可能返回小写或非法枚举，统一归一化；非法值用默认值，避免脏枚举进库 */
    private String normalizeEnum(String value, List<String> allowed, String fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        String upper = value.trim().toUpperCase();
        return allowed.contains(upper) ? upper : fallback;
    }

    private static int nz(Integer i) {
        return i == null ? 0 : i;
    }

    private static String clip(String text, int max) {
        if (text == null) {
            return null;
        }
        String t = text.strip();
        return t.length() <= max ? t : t.substring(0, max);
    }

    private static String abbreviate(String text, int max) {
        if (text == null) {
            return null;
        }
        return text.length() <= max ? text : text.substring(0, max);
    }
}
