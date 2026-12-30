package com.reporadar.modules.article.rule;

import com.reporadar.config.RadarProperties;
import com.reporadar.modules.collect.entity.RrRepo;
import com.reporadar.modules.issuecase.vo.CaseVO;
import com.reporadar.modules.issuecase.vo.EvidenceVO;
import com.reporadar.modules.score.entity.RrRepoScore;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 证据包构建器：把"程序确定性拿到的事实"整理成喂给 Writer 的文本。
 * <p>
 * 为什么证据包要单独一个类：
 * 贯穿规则是"事实由程序取，模型只归纳"。喂给模型的每一个数字、每一条案例都必须来自数据库，
 * 不能让模型自己去猜 Star 数或编一个 Issue。这个类就是"事实出口"，
 * 将来要换证据来源（加 README、加提交趋势）只改这里，Prompt 和 service 不用动。
 * <p>
 * 输出是纯文本而不是 JSON：Prompt 里按"【事实】【评分】【排障案例】"分段，
 * 模型更容易按段引用；同时这里负责截断，控制 token 成本。
 */
@Component
public class ArticleEvidenceBuilder {

    /**
     * 构建一个仓库的证据包。
     *
     * @param repo    仓库基础信息（M1 采集）
     * @param score   当天评分行（M3），可为 null（理论上入选仓库一定有分，防御性处理）
     * @param cases   M5 案例（已按等级排序，这里再截前 caseLimit 条）
     * @param cfg     截断参数
     */
    public String build(RrRepo repo, RrRepoScore score, List<CaseVO> cases, RadarProperties.Article cfg) {
        StringBuilder sb = new StringBuilder();

        // ===== 第一段：确定性事实（程序采集，模型不得修改）=====
        sb.append("【仓库事实】（以下字段由程序采集，引用时必须原样使用，不得改写数字）\n");
        sb.append("- 仓库全名：").append(repo.getFullName()).append('\n');
        sb.append("- 仓库地址：").append(repo.getHtmlUrl()).append('\n');
        sb.append("- 一句话描述：").append(nullToEmpty(repo.getDescription())).append('\n');
        sb.append("- 主要语言：").append(nullToEmpty(repo.getLanguage())).append('\n');
        sb.append("- 开源协议：").append(nullToEmpty(repo.getLicenseKey())).append('\n');
        sb.append("- Star 数：").append(nvl(repo.getStarCount())).append('\n');
        sb.append("- Fork 数：").append(nvl(repo.getForkCount())).append('\n');
        sb.append("- 开放 Issue 数：").append(nvl(repo.getOpenIssueCount())).append('\n');
        sb.append("- 默认分支：").append(nullToEmpty(repo.getDefaultBranch())).append('\n');
        sb.append("- 最近推送时间：").append(repo.getPushedAt() == null ? "未知" : repo.getPushedAt()).append('\n');
        sb.append("- 主页：").append(nullToEmpty(repo.getHomepage())).append('\n');
        if (Integer.valueOf(1).equals(repo.getIsFork())) {
            sb.append("- 注意：这是一个 Fork 仓库。\n");
        }
        if (Integer.valueOf(1).equals(repo.getIsArchived())) {
            sb.append("- 注意：该仓库已归档（不再维护）。\n");
        }

        // ===== 第二段：评分（M3 规则算出，不是模型打的）=====
        if (score != null) {
            sb.append("\n【规则评分】（SCORE_V1，满分 100，由规则计算，不是模型评价）\n");
            sb.append("- 总分：").append(score.getTotalScore()).append('\n');
            sb.append("- 热度分：").append(score.getHeatScore()).append("；健康分：").append(score.getHealthScore()).append("；学习分：").append(score.getLearningScore()).append("；风险扣分：").append(score.getRiskPenalty()).append('\n');
        }

        // ===== 第三段：M5 排障案例（带证据原文，是"痛点/冷静提醒"的主要依据）=====
        List<CaseVO> topCases = cases == null ? List.of() : cases.stream().limit(cfg.getCaseLimit()).toList();
        sb.append("\n【排障案例】（M5 规则抽取，证据等级：证据充分/中等/偏弱/未确认；" + "只有'证据充分'或'中等'的案例才能写成确定性结论，'偏弱/未确认'只能作为现象提及）\n");
        if (topCases.isEmpty()) {
            sb.append("- 本轮没有抽到带证据的排障案例，不要编造问题。\n");
        } else {
            int idx = 1;
            for (CaseVO c : topCases) {
                sb.append("\n案例 ").append(idx++).append("：#").append(c.getIssueNumber()).append(" ").append(nullToEmpty(c.getIssueTitle())).append('\n');
                sb.append("- 证据等级：").append(nullToEmpty(c.getConfidenceLevelLabel())).append("；修复状态：").append(nullToEmpty(c.getFixStatusLabel())).append("；问题类型：").append(nullToEmpty(c.getProblemTypeLabel())).append('\n');
                if (hasText(c.getProblemSummary())) {
                    sb.append("- 现象：").append(clip(c.getProblemSummary(), cfg.getQuoteCharLimit())).append('\n');
                }
                if (hasText(c.getRootCause())) {
                    sb.append("- 根因（原文摘录）：").append(clip(c.getRootCause(), cfg.getQuoteCharLimit())).append('\n');
                }
                if (hasText(c.getFixSummary())) {
                    sb.append("- 修复/规避：").append(clip(c.getFixSummary(), cfg.getQuoteCharLimit())).append('\n');
                }
                if (hasText(c.getLearningValue())) {
                    sb.append("- 学习提示：").append(clip(c.getLearningValue(), cfg.getQuoteCharLimit())).append('\n');
                }
                // 证据原文：让 Critic 能逐条核对"模型说的话有没有出处"
                if (c.getEvidences() != null && !c.getEvidences().isEmpty()) {
                    sb.append("- 证据原文：\n");
                    int q = 1;
                    for (EvidenceVO e : c.getEvidences()) {
                        if (!hasText(e.getQuoteText())) {
                            continue;
                        }
                        sb.append("  ").append(q++).append(". [").append(e.getEvidenceType()).append("] ").append(clip(e.getQuoteText(), cfg.getQuoteCharLimit())).append('\n');
                    }
                }
            }
        }

        // 总长度兜底：超了从尾部截断（案例排在后面，截尾部主要丢证据原文，不影响仓库事实）
        String text = sb.toString();
        int limit = cfg.getEvidenceCharLimit();
        if (text.length() > limit) {
            text = text.substring(0, limit) + "\n……（证据包超长，已截断）";
        }
        return text;
    }

    private static boolean hasText(String s) {
        return s != null && !s.isBlank();
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s.trim();
    }

    private static String nvl(Integer i) {
        return i == null ? "未知" : String.valueOf(i);
    }

    /** 截断单段文本，避免一条长评论把整个证据包撑爆 */
    private static String clip(String text, int max) {
        if (text == null) {
            return "";
        }
        String t = text.strip().replaceAll("\\s+", " ");
        return t.length() <= max ? t : t.substring(0, max) + "…";
    }
}