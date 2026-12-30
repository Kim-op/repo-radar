package com.reporadar.modules.article.rule;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.reporadar.modules.article.dto.CriticVerdict;
import com.reporadar.modules.article.dto.WriterArticle;

/**
 * 模型 JSON 输出解析器（纯静态，可单测）。
 * <p>
 * 为什么需要"宽容提取 + 严格映射"两层：
 * 即使用 Prompt 要求只输出 JSON，模型仍可能套一层 ```json 代码围栏、在前后加一句"好的，以下是"，
 * 甚至输出两个 JSON 对象。解析器先截取第一个 '{' 到最后一个 '}' 之间的内容，再交给 Jackson；
 * 但字段缺失/类型错误仍然直接抛异常——宽容格式，不宽容内容，避免把半张卡当成功。
 */
public final class ArticleJsonParser {

    /** 忽略未知字段：模型多返回一个字段不该让整条生成失败 */
    private static final ObjectMapper MAPPER = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    private ArticleJsonParser() {
    }

    public static WriterArticle parseWriter(String raw) {
        String json = extractJsonObject(raw);
        try {
            WriterArticle article = MAPPER.readValue(json, WriterArticle.class);
            if (isBlank(article.getTitle()) || isBlank(article.getOneLineIntro())) {
                throw new IllegalArgumentException("Writer JSON 缺少必填字段 title/oneLineIntro");
            }
            return article;
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("Writer 输出无法解析为项目卡 JSON：" + e.getMessage(), e);
        }
    }

    public static CriticVerdict parseCritic(String raw) {
        String json = extractJsonObject(raw);
        try {
            CriticVerdict verdict = MAPPER.readValue(json, CriticVerdict.class);
            if (verdict.getApproved() == null) {
                // 模型没给布尔结论时按"不通过"处理：宁可多走一轮重写，也不能把没复核的卡放过去
                verdict.setApproved(false);
            }
            if (verdict.getIssues() == null) {
                verdict.setIssues(java.util.List.of());
            }
            return verdict;
        } catch (Exception e) {
            throw new IllegalArgumentException("Critic 输出无法解析为复核 JSON：" + e.getMessage(), e);
        }
    }

    /** 从可能带围栏/解释文字的输出里截出最外层 JSON 对象字符串 */
    static String extractJsonObject(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("模型输出为空");
        }
        String text = raw.trim();
        // 去掉 markdown 代码围栏：```json ... ``` 或 ``` ... ```
        if (text.startsWith("```")) {
            int firstNewline = text.indexOf('\n');
            if (firstNewline > 0) {
                text = text.substring(firstNewline + 1);
            }
            int fenceEnd = text.lastIndexOf("```");
            if (fenceEnd >= 0) {
                text = text.substring(0, fenceEnd);
            }
            text = text.trim();
        }
        int start = text.indexOf('{');
        int end = text.lastIndexOf('}');
        if (start < 0 || end <= start) {
            throw new IllegalArgumentException("输出中找不到 JSON 对象：" + abbreviate(raw));
        }
        return text.substring(start, end + 1);
    }

    /** 把亮点数组序列化成落库的 JSON 字符串（null 安全） */
    public static String toHighlightsJson(java.util.List<String> highlights) {
        try {
            return MAPPER.writeValueAsString(highlights == null ? java.util.List.of() : highlights);
        } catch (Exception e) {
            return "[]";
        }
    }

    /** 把库里的 highlights_json 读回列表，供接口返回 */
    public static java.util.List<String> readHighlights(String json) {
        if (json == null || json.isBlank()) {
            return java.util.List.of();
        }
        try {
            JsonNode node = MAPPER.readTree(json);
            if (!node.isArray()) {
                return java.util.List.of();
            }
            java.util.List<String> list = new java.util.ArrayList<>();
            node.forEach(n -> {
                if (n != null && !n.asText().isBlank()) {
                    list.add(n.asText());
                }
            });
            return list;
        } catch (Exception e) {
            return java.util.List.of();
        }
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private static String abbreviate(String s) {
        if (s == null) {
            return "null";
        }
        return s.length() <= 200 ? s : s.substring(0, 200) + "…";
    }
}