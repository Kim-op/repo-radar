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
        return extractJsonValue(raw, '{', '}');
    }

    /**
     * 历史卡速读回填的专用解析：模型既可能回对象 {"quickRead":[...]}，也可能直接回 [...],
     * 两种都认。条数/长度的清洗不在这里做，交给 service 的 normalize，保持"解析只管结构"。
     *
     * @return 解析不出结构时返回空列表（调用方据此把这张卡记为"回填失败"，不落脏数据）
     */
    public static java.util.List<String> parseQuickRead(String raw) {
        String json;
        try {
            // 不能只看开头是不是 "["：模型常常先寒暄一句再套围栏，
            // 所以要按 "哪个括号先出现" 来判断这段输出是数组还是对象
            String text = stripFence(raw);
            int obj = text.indexOf('{');
            int arr = text.indexOf('[');
            if (obj < 0 && arr < 0) {
                return java.util.List.of();
            }
            json = (arr >= 0 && (obj < 0 || arr < obj))
                    ? extractJsonValue(text, '[', ']')
                    : extractJsonValue(text, '{', '}');
        } catch (IllegalArgumentException e) {
            return java.util.List.of();
        }
        try {
            JsonNode node = MAPPER.readTree(json);
            if (node.isObject()) {
                node = node.path("quickRead");
            }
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

    /** 通用：去围栏后截出最外层 open/close 之间的内容 */
    private static String extractJsonValue(String raw, char open, char close) {
        String text = stripFence(raw);
        int start = text.indexOf(open);
        int end = text.lastIndexOf(close);
        if (start < 0 || end <= start) {
            throw new IllegalArgumentException("输出中找不到 JSON 结构：" + abbreviate(raw));
        }
        return text.substring(start, end + 1);
    }

    /** 去掉 markdown 代码围栏与首尾空白：```json ... ``` 或 ``` ... ``` */
    private static String stripFence(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("模型输出为空");
        }
        String text = raw.trim();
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
        return text;
    }

    /** 把亮点数组序列化成落库的 JSON 字符串（null 安全） */
    public static String toHighlightsJson(java.util.List<String> highlights) {
        return toJsonArray(highlights);
    }

    /** 通用：把字符串数组写成 JSON 落库（highlights_json / quick_read_json 共用） */
    public static String toJsonArray(java.util.List<String> values) {
        try {
            return MAPPER.writeValueAsString(values == null ? java.util.List.of() : values);
        } catch (Exception e) {
            return "[]";
        }
    }

    /** 把库里的 highlights_json 读回列表，供接口返回 */
    public static java.util.List<String> readHighlights(String json) {
        return readStringList(json);
    }

    /**
     * 把库里的 JSON 字符串数组读回列表（highlights_json / quick_read_json 共用）。
     * null、空串、非数组、坏 JSON 一律返回空列表——展示层拿到空列表就不渲染，
     * 不让一条脏数据把整个卡片列表打挂。
     */
    public static java.util.List<String> readStringList(String json) {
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

    /**
     * 速读三条的清洗规则（Writer 生成与历史回填共用，保证两条产出路径同一口径）：
     * 去空、去重、最多 3 条、单条截到 40 字，少于 2 条视为不合格返回空列表。
     * <p>
     * 为什么放宽到 40 字而不是硬截 22：截断会把句子剪成半句（"支持 Playwright 与 MCP" 变
     * "支持 Playwright 与"），展示层用 CSS 省略号处理更稳，库里保留完整原句便于追溯。
     * 22 字的硬要求由 Prompt + Critic 在生成侧把关，这里只做"别让一个字穿帮整卡崩"的兜底。
     */
    public static java.util.List<String> cleanQuickRead(java.util.List<String> raw) {
        java.util.List<String> out = new java.util.ArrayList<>();
        if (raw == null) {
            return out;
        }
        for (String s : raw) {
            if (s == null || s.isBlank()) {
                continue;
            }
            String v = s.trim().replaceAll("\\s+", " ");
            if (v.length() > 40) {
                v = v.substring(0, 40);
            }
            if (!out.contains(v)) {
                out.add(v);
            }
            if (out.size() == 3) {
                break;
            }
        }
        return out.size() >= 2 ? out : java.util.List.of();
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