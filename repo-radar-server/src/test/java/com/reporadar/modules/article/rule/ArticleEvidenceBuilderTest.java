package com.reporadar.modules.article.rule;

import com.reporadar.config.RadarProperties;
import com.reporadar.modules.collect.entity.RrRepo;
import com.reporadar.modules.issuecase.vo.CaseVO;
import com.reporadar.modules.issuecase.vo.EvidenceVO;
import com.reporadar.modules.score.entity.RrRepoScore;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * ArticleEvidenceBuilder 单测：证据包是"模型只归纳、事实程序给"的边界，
 * 截断和空值处理必须在不调模型的情况下锁死。
 */
class ArticleEvidenceBuilderTest {

    private final ArticleEvidenceBuilder builder = new ArticleEvidenceBuilder();

    private RadarProperties.Article cfg(int caseLimit, int quoteLimit, int charLimit) {
        RadarProperties.Article c = new RadarProperties.Article();
        c.setCaseLimit(caseLimit);
        c.setQuoteCharLimit(quoteLimit);
        c.setEvidenceCharLimit(charLimit);
        return c;
    }

    private RrRepo repo() {
        RrRepo r = new RrRepo();
        r.setId(7L);
        r.setFullName("LewisOrton/tailremote");
        r.setHtmlUrl("https://github.com/LewisOrton/tailremote");
        r.setDescription("remote tail log tool");
        r.setLanguage("Go");
        r.setLicenseKey("MIT");
        r.setStarCount(123);
        r.setForkCount(4);
        r.setOpenIssueCount(2);
        r.setDefaultBranch("main");
        return r;
    }

    private RrRepoScore score() {
        RrRepoScore s = new RrRepoScore();
        s.setTotalScore(new BigDecimal("95.42"));
        s.setHeatScore(new BigDecimal("90.00"));
        s.setHealthScore(new BigDecimal("96.00"));
        s.setLearningScore(new BigDecimal("98.00"));
        s.setRiskPenalty(BigDecimal.ZERO);
        return s;
    }

    private CaseVO caseVO(int number, String summary, String quote) {
        CaseVO c = new CaseVO();
        c.setIssueNumber(number);
        c.setIssueTitle("title " + number);
        c.setConfidenceLevelLabel("证据充分");
        c.setFixStatusLabel("已修复");
        c.setProblemTypeLabel("空指针");
        c.setProblemSummary(summary);
        c.setRootCause("root");
        c.setFixSummary("fix");
        c.setLearningValue("learn");
        EvidenceVO e = new EvidenceVO();
        e.setEvidenceType("ISSUE_COMMENT");
        e.setQuoteText(quote);
        c.setEvidences(List.of(e));
        return c;
    }

    @Test
    void buildContainsFactsScoreAndCases() {
        String pack = builder.build(repo(), score(),
                List.of(caseVO(10, "现象", "评论原文")), cfg(3, 300, 6000));

        assertTrue(pack.contains("LewisOrton/tailremote"));
        assertTrue(pack.contains("123"));
        assertTrue(pack.contains("95.42"));
        assertTrue(pack.contains("证据充分"));
        assertTrue(pack.contains("#10"));
        assertTrue(pack.contains("评论原文"));
    }

    @Test
    void caseLimitTruncatesList() {
        List<CaseVO> cases = new ArrayList<>();
        for (int i = 1; i <= 10; i++) {
            cases.add(caseVO(i, "s" + i, "q" + i));
        }
        String pack = builder.build(repo(), score(), cases, cfg(3, 300, 60000));
        // 只保留前 3 条：#1 #2 #3 在，#4 不在
        assertTrue(pack.contains("#1") && pack.contains("#3"));
        assertFalse(pack.contains("#4"));
    }

    @Test
    void quoteCharLimitTruncatesLongQuote() {
        String longQuote = "x".repeat(1000);
        String pack = builder.build(repo(), score(),
                List.of(caseVO(1, "s", longQuote)), cfg(3, 50, 60000));
        // 截断后不应包含完整 1000 个 x
        assertFalse(pack.contains("x".repeat(1000)));
        assertTrue(pack.contains("…"));
    }

    @Test
    void totalCharLimitAppendsMarker() {
        List<CaseVO> cases = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            cases.add(caseVO(i, "y".repeat(500), "z".repeat(500)));
        }
        String pack = builder.build(repo(), score(), cases, cfg(3, 300, 800));
        // 截断后 = 前 800 字 + 换行 + 提示语，给 30 字余量（提示语本身约 14 字符）
        assertTrue(pack.length() <= 830, "actual=" + pack.length());
        assertTrue(pack.contains("证据包超长"));
    }

    @Test
    void emptyCasesAndNullScoreAreSafe() {
        String pack = builder.build(repo(), null, null, cfg(3, 300, 6000));
        assertTrue(pack.contains("没有抽到带证据的排障案例"));
        assertFalse(pack.contains("规则评分"));
    }

    @Test
    void archivedAndForkFlagsRendered() {
        RrRepo r = repo();
        r.setIsFork(1);
        r.setIsArchived(1);
        String pack = builder.build(r, score(), List.of(), cfg(3, 300, 6000));
        assertTrue(pack.contains("Fork 仓库"));
        assertTrue(pack.contains("已归档"));
    }
}