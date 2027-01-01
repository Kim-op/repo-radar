package com.reporadar.modules.article.service.impl;

import com.reporadar.config.RadarProperties;
import com.reporadar.modules.article.llm.LlmGateway;
import com.reporadar.modules.article.mapper.RrRepoArticleMapper;
import com.reporadar.modules.article.mapper.RrRepoArticleMapper.ArticleListRow;
import com.reporadar.modules.article.rule.ArticleJsonParser;
import com.reporadar.modules.article.rule.PromptTemplates;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * 历史卡速读回填（"平行压缩"）。
 * <p>
 * 背景：速读（quickRead）是 WRITER_V2 起才有的字段，之前 3 期共 30 张卡已经 APPROVED 并发布，
 * 库里 quick_read_json 全是 null，首页会有一批卡"没有速读"。
 * <p>
 * 做法：不重跑整条链（重跑会重新评审、可能改动已定稿的评分与刊期），只把这张卡<b>已有</b>的
 * 一句话定位 / 亮点 / 冷静提醒 / 前置知识压成 3 句，写回 quick_read_json 一列。
 * <p>
 * 三条设计约束：
 * <ol>
 *   <li>幂等：只挑 quick_read_json IS NULL 的行，重复调用不会覆盖已有结果，也不会多花模型调用；</li>
 *   <li>不污染定稿内容：UPDATE 只写 quick_read_json 与 update_time，绝不碰标题/亮点/评分/评审状态；</li>
 *   <li>可灰度：dryRun=true 只跑模型不落库，limit 控制这一批压几张，便于先看几条效果再全量。</li>
 * </ol>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class QuickReadBackfillService {

    private final RrRepoArticleMapper articleMapper;
    private final LlmGateway llmGateway;
    private final RadarProperties props;

    /** 回填结果：给后台一个能看懂进度与失败原因的汇总 */
    public record BackfillResult(boolean dryRun, int totalCards, int withQuickReadBefore,
                                 int candidates, int filled, int failed,
                                 List<String> samples, List<String> failures) {
    }

    /**
     * 跑一批回填。
     *
     * @param dryRun true=只调模型不落库（先看效果）；false=写回库
     * @param limit  这一批最多处理几张（<=0 表示不限，即剩余全部）
     */
    public BackfillResult backfill(boolean dryRun, int limit) {
        int total = articleMapper.countAll();
        int withQuickRead = articleMapper.countWithQuickRead();
        List<ArticleListRow> missing = articleMapper.selectQuickReadMissing();
        int candidateCount = missing.size();

        if (!props.getArticle().isQuickReadEnabled()) {
            // 开关关掉时回填没有意义：读接口本来就会滤掉速读，压出来也看不见
            return new BackfillResult(dryRun, total, withQuickRead, candidateCount, 0, 0,
                    List.of(), List.of("radar.article.quick-read-enabled=false，已跳过"));
        }
        if (missing.isEmpty()) {
            return new BackfillResult(dryRun, total, withQuickRead, 0, 0, 0, List.of(), List.of());
        }

        int budget = limit > 0 ? Math.min(limit, missing.size()) : missing.size();
        int filled = 0;
        int failed = 0;
        List<String> samples = new ArrayList<>();
        List<String> failures = new ArrayList<>();

        for (ArticleListRow row : missing.subList(0, budget)) {
            try {
                List<String> quickRead = compressOne(row);
                if (quickRead.isEmpty()) {
                    failed++;
                    failures.add("id=" + row.getId() + " 模型没给出至少 2 条合格速读，跳过不落库");
                    continue;
                }
                if (!dryRun) {
                    articleMapper.updateQuickReadJson(row.getId(), ArticleJsonParser.toJsonArray(quickRead));
                }
                filled++;
                if (samples.size() < 3) {
                    samples.add(row.getRepoFullName() + " → " + String.join(" / ", quickRead));
                }
                log.info("速读回填 id={} repo={} 条数={} dryRun={}",
                        row.getId(), row.getRepoFullName(), quickRead.size(), dryRun);
            } catch (Exception e) {
                // 单张失败不影响整批：这类卡留空，前端不渲染，下次再跑还会被选中
                failed++;
                failures.add("id=" + row.getId() + " " + e.getMessage());
                log.warn("速读回填失败 id={} repo={}：{}", row.getId(), row.getRepoFullName(), e.getMessage());
            }
        }

        log.info("速读回填完成 dryRun={} 候选 {} 处理 {} 成功 {} 失败 {}",
                dryRun, candidateCount, budget, filled, failed);
        return new BackfillResult(dryRun, total, withQuickRead, candidateCount, filled, failed, samples, failures);
    }

    /** 单张卡压一次：只喂已有字段，一次调用，解析不出就抛给上层记失败 */
    private List<String> compressOne(ArticleListRow row) {
        String highlights = String.join("；", ArticleJsonParser.readStringList(row.getHighlightsJson()));
        String userPrompt = PromptTemplates.quickReadBackfillUser(
                row.getRepoFullName(), row.getTitle(), row.getOneLineIntro(),
                highlights, row.getCautionText(), row.getPrerequisites());

        // roleType 用固定值 QUICK_READ，和 WRITER/CRITIC 分开统计，方便算回填花了多少 token
        LlmGateway.ChatResult result = llmGateway.chat(
                "QUICK_READ", PromptTemplates.QUICK_READ_BACKFILL_VERSION,
                "qr-backfill-" + row.getId(),
                PromptTemplates.quickReadBackfillSystem(), userPrompt);

        return ArticleJsonParser.cleanQuickRead(ArticleJsonParser.parseQuickRead(result.text()));
    }
}
