package com.reporadar.modules.clean.rule;

import com.reporadar.config.RadarProperties;
import com.reporadar.modules.clean.enums.RejectReason;
import com.reporadar.modules.collect.entity.RrRepo;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 清洗规则单元测试。
 * <p>
 * 为什么这些测试不起 Spring：规则被设计成纯函数（只吃 CleanContext，不查库），
 * 所以 new 一个规则 + 造一个上下文就能断言。整个测试类跑完不到 1 秒，
 * 提交前随手跑一遍就知道规则有没有被改坏——这是 03 文档里 M2 的验收标准之一。
 * <p>
 * 每个测试都从 baseRepo() 这个"各方面都合格"的仓库出发，只改要测的那一个字段，
 * 这样断言失败时能立刻定位是哪条规则的问题，而不是被其他字段干扰。
 */
class CleanRuleTest {

    /** 清洗参数用默认值，不读配置文件：单测要能被任何人任何机器稳定复现 */
    private final RadarProperties.Clean props = new RadarProperties.Clean();

    /** 默认上下文：今天是系统日期，同日同名计数为空（表示没有重复） */
    private CleanContext ctx(RrRepo repo) {
        return new CleanContext(repo, LocalDate.now(), props, Map.of());
    }

    @Test
    @DisplayName("归档仓库应被拒绝")
    void archivedRepoShouldBeRejected() {
        RrRepo repo = baseRepo();
        repo.setIsArchived(1);

        CleanVerdict verdict = new ArchivedRule().check(ctx(repo));

        assertFalse(verdict.passed());
        assertEquals(RejectReason.ARCHIVED, verdict.reason());
    }

    @Test
    @DisplayName("禁用仓库应被拒绝")
    void disabledRepoShouldBeRejected() {
        RrRepo repo = baseRepo();
        repo.setIsDisabled(1);

        CleanVerdict verdict = new ArchivedRule().check(ctx(repo));

        assertFalse(verdict.passed());
        assertEquals(RejectReason.ARCHIVED, verdict.reason());
    }

    @Test
    @DisplayName("带 [bot] 后缀的账号应被拒绝")
    void botSuffixShouldBeRejected() {
        RrRepo repo = baseRepo();
        repo.setOwnerLogin("dependabot[bot]");

        CleanVerdict verdict = new BotRule().check(ctx(repo));

        assertFalse(verdict.passed());
        assertEquals(RejectReason.BOT, verdict.reason());
        // 明细里必须带上命中的后缀，否则事后不知道是被哪条判掉的
        assertTrue(verdict.detail().contains("[bot]"));
    }

    @Test
    @DisplayName("机器人名单里的账号应被拒绝")
    void listedBotLoginShouldBeRejected() {
        RrRepo repo = baseRepo();
        repo.setOwnerLogin("Renovate");

        CleanVerdict verdict = new BotRule().check(ctx(repo));

        assertFalse(verdict.passed());
        assertEquals(RejectReason.BOT, verdict.reason());
    }

    @Test
    @DisplayName("普通账号不应被误判成机器人")
    void normalOwnerShouldPassBotRule() {
        RrRepo repo = baseRepo();
        repo.setOwnerLogin("robotframework");   // 名字里含 bot，但不在名单里也不算后缀

        CleanVerdict verdict = new BotRule().check(ctx(repo));

        assertTrue(verdict.passed());
    }

    @Test
    @DisplayName("fork 仓库应被判定为重复")
    void forkRepoShouldBeRejectedAsDuplicate() {
        RrRepo repo = baseRepo();
        repo.setIsFork(1);

        CleanVerdict verdict = new DuplicateRule().check(ctx(repo));

        assertFalse(verdict.passed());
        assertEquals(RejectReason.DUPLICATE, verdict.reason());
    }

    @Test
    @DisplayName("同日同名出现两次应被判定为重复")
    void sameNameTwiceShouldBeRejectedAsDuplicate() {
        RrRepo repo = baseRepo();
        // 手工造一个"这个名字出现了 2 次"的上下文
        CleanContext ctx = new CleanContext(repo, LocalDate.now(), props,
                Map.of(repo.getFullName(), 2));

        CleanVerdict verdict = new DuplicateRule().check(ctx);

        assertFalse(verdict.passed());
        assertEquals(RejectReason.DUPLICATE, verdict.reason());
    }

    @Test
    @DisplayName("超过停更阈值应被拒绝")
    void staleRepoShouldBeRejected() {
        RrRepo repo = baseRepo();
        // 阈值 180 天，这里造 200 天前推送
        repo.setPushedAt(LocalDateTime.now().minusDays(200));

        CleanVerdict verdict = new StaleRule().check(ctx(repo));

        assertFalse(verdict.passed());
        assertEquals(RejectReason.STALE, verdict.reason());
    }

    @Test
    @DisplayName("刚推送过的仓库不应被判定停更")
    void activeRepoShouldPassStaleRule() {
        RrRepo repo = baseRepo();
        repo.setPushedAt(LocalDateTime.now().minusDays(3));

        CleanVerdict verdict = new StaleRule().check(ctx(repo));

        assertTrue(verdict.passed());
    }

    @Test
    @DisplayName("没有推送时间时不判停更，应放行")
    void nullPushedAtShouldPass() {
        RrRepo repo = baseRepo();
        repo.setPushedAt(null);

        CleanVerdict verdict = new StaleRule().check(ctx(repo));

        // 数据缺失不是"项目死了"，这条规则不该背这个锅
        assertTrue(verdict.passed());
    }

    @Test
    @DisplayName("Star 低于门槛应被判定为空壳")
    void lowStarShouldBeRejectedAsShell() {
        RrRepo repo = baseRepo();
        repo.setStarCount(5);

        CleanVerdict verdict = new ShellRule().check(ctx(repo));

        assertFalse(verdict.passed());
        assertEquals(RejectReason.SHELL, verdict.reason());
    }

    @Test
    @DisplayName("Star 够但描述极短且无主页，应被判定为空壳")
    void shortDescriptionWithoutHomepageShouldBeShell() {
        RrRepo repo = baseRepo();
        repo.setStarCount(5000);
        repo.setDescription("test");     // 远低于 20 字的门槛
        repo.setHomepage(null);

        CleanVerdict verdict = new ShellRule().check(ctx(repo));

        assertFalse(verdict.passed());
        assertEquals(RejectReason.SHELL, verdict.reason());
    }

    @Test
    @DisplayName("描述短但有主页，不算空壳")
    void shortDescriptionWithHomepageShouldPass() {
        RrRepo repo = baseRepo();
        repo.setStarCount(5000);
        repo.setDescription("tiny lib");
        repo.setHomepage("https://example.dev");

        CleanVerdict verdict = new ShellRule().check(ctx(repo));

        assertTrue(verdict.passed());
    }

    @Test
    @DisplayName("没有许可证应被拒绝")
    void missingLicenseShouldBeRejected() {
        RrRepo repo = baseRepo();
        repo.setLicenseKey(null);

        CleanVerdict verdict = new LicenseRule().check(ctx(repo));

        assertFalse(verdict.passed());
        assertEquals(RejectReason.NO_LICENSE, verdict.reason());
    }

    @Test
    @DisplayName("许可证是空字符串也应被拒绝")
    void blankLicenseShouldBeRejected() {
        RrRepo repo = baseRepo();
        repo.setLicenseKey("   ");

        CleanVerdict verdict = new LicenseRule().check(ctx(repo));

        // 只判 null 会漏掉空串这种脏数据，这个用例就是守这个边界
        assertFalse(verdict.passed());
        assertEquals(RejectReason.NO_LICENSE, verdict.reason());
    }

    @Test
    @DisplayName("低星仓库描述命中引流词应被判定为营销")
    void marketingDescriptionShouldBeRejected() {
        RrRepo repo = baseRepo();
        repo.setStarCount(80);
        repo.setDescription("Java 面试题库，加微信免费领取完整版");

        CleanVerdict verdict = new MarketingRule().check(ctx(repo));

        assertFalse(verdict.passed());
        assertEquals(RejectReason.MARKETING, verdict.reason());
    }

    @Test
    @DisplayName("高星项目描述里出现引流词不算营销")
    void highStarMarketingWordsShouldPass() {
        RrRepo repo = baseRepo();
        repo.setStarCount(80000);    // 超过 marketingStarCeiling
        repo.setDescription("A framework. Subscribe to our newsletter for updates.");

        CleanVerdict verdict = new MarketingRule().check(ctx(repo));

        // 大项目描述里出现 subscribe 是常态，不能一刀切杀掉
        assertTrue(verdict.passed());
    }

    @Test
    @DisplayName("各方面合格的仓库应全部规则通过")
    void qualifiedRepoShouldPassAllRules() {
        RrRepo repo = baseRepo();
        CleanContext ctx = ctx(repo);

        assertTrue(new ArchivedRule().check(ctx).passed());
        assertTrue(new BotRule().check(ctx).passed());
        assertTrue(new DuplicateRule().check(ctx).passed());
        assertTrue(new StaleRule().check(ctx).passed());
        assertTrue(new ShellRule().check(ctx).passed());
        assertTrue(new LicenseRule().check(ctx).passed());
        assertTrue(new MarketingRule().check(ctx).passed());
    }

    /**
     * 造一个"各方面都合格"的仓库：有证、有描述、有主页、Star 够、不是 fork、
     * 没归档、昨天刚推送。测试只改需要验证的那一个字段。
     */
    private RrRepo baseRepo() {
        RrRepo repo = new RrRepo();
        repo.setId(1L);
        repo.setFullName("demo/qualified");
        repo.setOwnerLogin("demo");
        repo.setDescription("A small but complete HTTP client written for learning, with tests.");
        repo.setHomepage("https://demo.dev");
        repo.setLanguage("Java");
        repo.setLicenseKey("mit");
        repo.setStarCount(1200);
        repo.setForkCount(80);
        repo.setIsFork(0);
        repo.setIsArchived(0);
        repo.setIsDisabled(0);
        repo.setPushedAt(LocalDateTime.now().minusDays(1));
        return repo;
    }
}