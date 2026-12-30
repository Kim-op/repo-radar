package com.reporadar.modules.issuecase.rule;

import com.reporadar.modules.issuecase.entity.RrIssue;
import com.reporadar.modules.issuecase.entity.RrIssueComment;
import com.reporadar.modules.issuecase.entity.RrPullRequest;
import com.reporadar.modules.issuecase.enums.EvidenceLevel;
import com.reporadar.modules.issuecase.enums.FixStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * M5 证据评级 / 文本特征的离线单测。
 * <p>
 * 为什么必须有：M5 的验收点就是"证据等级判得对不对"，
 * 而这个判断是纯函数，喂字符串就能测——不需要数据库、不需要 GitHub、不需要起 Spring。
 * 五档判定每条都补一个用例，改阈值时立刻能看出哪一档被改坏了。
 */
class CaseGraderTest {

    // ---------- 造数据的小工具 ----------

    private static RrIssue issue(String body, String state) {
        RrIssue i = new RrIssue();
        i.setTitle("test title");
        i.setBodyText(body);
        i.setState(state);
        return i;
    }

    private static List<RrIssueComment> comments(String... texts) {
        List<RrIssueComment> list = new ArrayList<>();
        for (String t : texts) {
            RrIssueComment c = new RrIssueComment();
            c.setCommentText(t);
            list.add(c);
        }
        return list;
    }

    private static RrPullRequest pr(boolean merged) {
        RrPullRequest p = new RrPullRequest();
        p.setPrNumber(88);
        p.setMerged(merged ? 1 : 0);
        return p;
    }

    private static final String STACK_BODY = """
            崩溃了，报错如下：
            Exception in thread "main" java.lang.NullPointerException
                at com.reporadar.demo.Foo.bar(Foo.java:42)
            Steps to reproduce:
            1. 打开 demo
            2. 点击按钮
            Expected behavior: 正常返回
            """;

    private static final String REPRO_ONLY_BODY = """
            Steps to reproduce:
            1. 打开设置页
            2. 切换到暗色主题
            Expected behavior: 主题生效
            Actual behavior: 页面变白
            """;

    private static final String DESC_ONLY_BODY = """
            这个页面的按钮在 Windows 上点了没反应，希望能修一下，谢谢。
            我用的系统比较旧，具体原因不太清楚，截图上能看到按钮是灰的。
            """;

    @Test
    @DisplayName("正文太短：直接未确认，不猜")
    void tooShort() {
        CaseGrader.Grade g = CaseGrader.grade(issue("Bug", "OPEN"), comments(), null, false);
        assertEquals(EvidenceLevel.NONE, g.level());
        assertEquals(FixStatus.INSUFFICIENT, g.status());
    }

    @Test
    @DisplayName("堆栈 + 复现 + 已合并修复 = 证据充分 / 已确认修复")
    void strongConfirmed() {
        CaseGrader.Grade g = CaseGrader.grade(issue(STACK_BODY, "CLOSED"), comments(), pr(true), true);
        assertEquals(EvidenceLevel.STRONG, g.level());
        assertEquals(FixStatus.CONFIRMED, g.status());
    }

    @Test
    @DisplayName("堆栈 + 复现 + Issue 还开着 = 证据充分 / 未解决")
    void strongUnresolved() {
        CaseGrader.Grade g = CaseGrader.grade(issue(STACK_BODY, "OPEN"), comments(), null, false);
        assertEquals(EvidenceLevel.STRONG, g.level());
        assertEquals(FixStatus.UNRESOLVED, g.status());
    }

    @Test
    @DisplayName("堆栈 + 复现 + 已关闭但没合并 PR = 证据充分 / 推断结论")
    void strongInferred() {
        CaseGrader.Grade g = CaseGrader.grade(issue(STACK_BODY, "CLOSED"), comments(), null, false);
        assertEquals(EvidenceLevel.STRONG, g.level());
        assertEquals(FixStatus.INFERRED, g.status());
    }

    @Test
    @DisplayName("只有复现步骤 + 已合并修复 = 中等 / 已确认修复")
    void mediumConfirmed() {
        CaseGrader.Grade g = CaseGrader.grade(issue(REPRO_ONLY_BODY, "CLOSED"), comments(), pr(true), true);
        assertEquals(EvidenceLevel.MEDIUM, g.level());
        assertEquals(FixStatus.CONFIRMED, g.status());
    }

    @Test
    @DisplayName("只有复现步骤、没有修复线索 = 证据偏弱")
    void weak() {
        CaseGrader.Grade g = CaseGrader.grade(issue(REPRO_ONLY_BODY, "OPEN"), comments(), null, false);
        assertEquals(EvidenceLevel.WEAK, g.level());
        assertEquals(FixStatus.UNRESOLVED, g.status());
    }

    @Test
    @DisplayName("只有文字描述 = 未确认（验收口径）")
    void none() {
        CaseGrader.Grade g = CaseGrader.grade(issue(DESC_ONLY_BODY, "OPEN"), comments(), null, false);
        assertEquals(EvidenceLevel.NONE, g.level());
        assertEquals(FixStatus.INSUFFICIENT, g.status());
    }

    @Test
    @DisplayName("堆栈写在评论里也算：正文一句话 + 首条回复贴堆栈")
    void stackInComment() {
        RrIssue i = issue("点一下按钮就崩了，日志见下面第一条回复，重复出现三次以上。", "OPEN");
        List<RrIssueComment> cs = comments("""
                Traceback (most recent call last):
                  File "app/main.py", line 12, in run
                ValueError: bad config
                """, "Steps to reproduce: 打开页面点按钮");
        CaseGrader.Grade g = CaseGrader.grade(i, cs, null, false);
        assertEquals(EvidenceLevel.STRONG, g.level());
    }

    @Test
    @DisplayName("环境信息不算复现步骤：只有 Environment 段时不得升档")
    void environmentIsNotRepro() {
        String body = """
                ## Environment
                - macOS 15.2, M1
                - app v0.3.0
                ## What happens
                页面打开是白屏，重启也没用，重装过一次仍然白屏。
                """;
        assertFalse(IssueText.hasReproSteps(body));
        CaseGrader.Grade g = CaseGrader.grade(issue(body, "OPEN"), comments(), null, false);
        assertEquals(EvidenceLevel.NONE, g.level());
    }

    @Test
    @DisplayName("堆栈识别：行首 at 调用帧 / Python File 行 / 报错头都算，普通'遇到错误'不算")
    void stackDetection() {
        assertTrue(IssueText.hasStackTrace("    at com.foo.Bar.baz(Bar.java:12)"));
        assertTrue(IssueText.hasStackTrace("  File \"app/main.py\", line 12"));
        assertTrue(IssueText.hasStackTrace("TypeError: cannot read property"));
        assertTrue(IssueText.hasStackTrace("npm ERR! code ELIFECYCLE"));
        assertFalse(IssueText.hasStackTrace("我遇到一个错误，页面打不开，麻烦看看"));
    }

    @Test
    @DisplayName("复现步骤识别：中英文都要认，'reproduced' 也算")
    void reproDetection() {
        assertTrue(IssueText.hasReproSteps("Steps to reproduce: ..."));
        assertTrue(IssueText.hasReproSteps("Expected behaviour: 正常"));
        assertTrue(IssueText.hasReproSteps("Also reproduced with a source build"));
        assertTrue(IssueText.hasReproSteps("复现步骤：1. 打开 2. 点击"));
        assertFalse(IssueText.hasReproSteps("环境：macOS 15"));
    }

    @Test
    @DisplayName("正文清理：HTML 注释与勾选清单不算有效内容")
    void clean() {
        String body = """
                <!-- 模板注释 -->
                - [x] I have searched existing issues
                - [ ] I can reproduce
                实际现象：导出 PDF 时中文变方块。
                """;
        String cleaned = IssueText.clean(body);
        assertFalse(cleaned.contains("I have searched"));
        assertTrue(cleaned.contains("中文变方块"));
    }
}