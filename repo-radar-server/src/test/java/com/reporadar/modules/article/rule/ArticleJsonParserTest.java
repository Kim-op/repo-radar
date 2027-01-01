package com.reporadar.modules.article.rule;

import com.reporadar.modules.article.dto.CriticVerdict;
import com.reporadar.modules.article.dto.WriterArticle;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * ArticleJsonParser 单测：覆盖模型真实输出里最常见的"不规矩"形态。
 * 不发网络请求，纯本地跑，验证"宽容提取 + 严格校验"两层行为。
 */
class ArticleJsonParserTest {

    @Test
    void parseWriterPlainJson() {
        String raw = """
                {"title":"RepoRadar 项目卡","oneLineIntro":"一句话介绍",
                 "problemSolved":"解决了什么","highlights":["亮点1","亮点2"],
                 "learningLevel":"CAREFUL_READ","suitableLevel":"MIDDLE",
                 "estimatedTime":"2 小时","prerequisites":"Spring Boot","cautionText":"注意"}
                """;
        WriterArticle a = ArticleJsonParser.parseWriter(raw);
        assertEquals("RepoRadar 项目卡", a.getTitle());
        assertEquals(2, a.getHighlights().size());
        assertEquals("CAREFUL_READ", a.getLearningLevel());
    }

    @Test
    void parseWriterWithCodeFenceAndPreamble() {
        // 模型喜欢先说一句"好的，以下是 JSON"再套围栏，必须能截出来
        String raw = """
                                好的，以下是生成结果：
                                ```json
                                {"title":"带围栏","oneLineIntro":"介绍","highlights":[]}
                                希望对你有帮助。
                """;
        WriterArticle a = ArticleJsonParser.parseWriter(raw);
        assertEquals("带围栏", a.getTitle());
    }

    @Test
    void parseWriterMissingRequiredFieldThrows() {
        assertThrows(IllegalArgumentException.class,
                () -> ArticleJsonParser.parseWriter("{\"title\":\"只有标题\"}"));
    }

    @Test
    void parseCriticApproved() {
        CriticVerdict v = ArticleJsonParser.parseCritic(
                "json\n{\"approved\":true,\"score\":88,\"issues\":[],\"rejectReason\":null}\n");
        assertTrue(v.getApproved());
        assertEquals(88, v.getScore());
        assertTrue(v.getIssues().isEmpty());
    }

    @Test
    void parseCriticMissingApprovedTreatedAsReject() {
        // 没给布尔结论时按不通过处理：宁可多一轮重写，不能放过未复核卡片
        CriticVerdict v = ArticleJsonParser.parseCritic("{\"score\":60,\"issues\":[\"缺证据\"]}");
        assertFalse(v.getApproved());
        assertEquals(1, v.getIssues().size());
    }

    @Test
    void parseEmptyOrNoJsonThrows() {
        assertThrows(IllegalArgumentException.class, () -> ArticleJsonParser.parseWriter(""));
        assertThrows(IllegalArgumentException.class,
                () -> ArticleJsonParser.parseCritic("我无法生成 JSON"));
    }

    @Test
    void highlightsJsonRoundTripAndDirtyData() {
        String json = ArticleJsonParser.toHighlightsJson(List.of("a", "b"));
        assertEquals(List.of("a", "b"), ArticleJsonParser.readHighlights(json));
        // 脏数据不能炸接口
        assertEquals(List.of(), ArticleJsonParser.readHighlights(null));
        assertEquals(List.of(), ArticleJsonParser.readHighlights("not-json"));
        assertEquals(List.of(), ArticleJsonParser.readHighlights("{\"x\":1}"));
    }

    @Test
    void parseQuickReadAcceptsArrayAndObjectAndFence() {
        // 回填时模型可能直接回数组
        assertEquals(List.of("它做什么", "最值得看的一处", "上手门槛"),
                ArticleJsonParser.parseQuickRead("[\"它做什么\",\"最值得看的一处\",\"上手门槛\"]"));
        // WRITER_V2 形态：包在对象里
        assertEquals(3, ArticleJsonParser.parseQuickRead(
                "{\"title\":\"x\",\"quickRead\":[\"a\",\"b\",\"c\"]}").size());
        // 带围栏 + 前后寒暄
        assertEquals(3, ArticleJsonParser.parseQuickRead(
                "好的：\n```json\n[\"a\",\"b\",\"c\"]\n```\n以上。").size());
        // 解析不出结构就当没有，不能抛异常把整批回填打断
        assertEquals(List.of(), ArticleJsonParser.parseQuickRead("我无法压缩"));
        assertEquals(List.of(), ArticleJsonParser.parseQuickRead(null));
        assertEquals(List.of(), ArticleJsonParser.parseQuickRead("{\"quickRead\":\"不是数组\"}"));
    }

    @Test
    void cleanQuickReadEnforcesCountAndDedup() {
        // 正常 3 条原样保留
        assertEquals(List.of("a1", "b2", "c3"),
                ArticleJsonParser.cleanQuickRead(List.of("a1", "b2", "c3")));
        // 超过 3 条只留前 3 条
        assertEquals(3, ArticleJsonParser.cleanQuickRead(List.of("a", "b", "c", "d")).size());
        // 空串/重复被剔掉；只剩 1 条视为不合格（宁可不显示，也不把半句当速读）
        assertEquals(List.of(), ArticleJsonParser.cleanQuickRead(List.of("a", "", "a")));
        assertEquals(List.of(), ArticleJsonParser.cleanQuickRead(List.of()));
        assertEquals(List.of(), ArticleJsonParser.cleanQuickRead(null));
        // 超长单条截到 40 字，而不是整条丢弃
        String longLine = "速".repeat(50);
        List<String> cleaned = ArticleJsonParser.cleanQuickRead(List.of(longLine, "第二条"));
        assertEquals(40, cleaned.get(0).length());
        assertEquals(2, cleaned.size());
    }
}