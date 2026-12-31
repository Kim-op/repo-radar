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
}