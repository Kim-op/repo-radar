package com.reporadar.modules.issuecase.rule;

import com.reporadar.modules.issuecase.enums.ProblemType;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Issue 文本分析工具（纯静态方法，无状态、无 IO）。
 * <p>
 * 为什么单独一个类而不是散在 service 里：
 * 这些判定（有没有堆栈、有没有复现步骤、提到哪些路径）是 M5 全部判断的基础，
 * 抽出来之后 grader / extractor / matcher 都调它，口径只有一个；
 * 而且这些方法是纯函数，将来写单测直接喂字符串就能测，不用起 Spring。
 * <p>
 * 判定全部用"特征词命中"，宁可漏判也不许臆断——
 * 一条 Issue 被误判成"有复现步骤"，会直接抬高它的证据等级，进而出现在日报里。
 */
public final class IssueText {

    /** 摘要段落的最小有效长度：短于这个的段落多半是标题或"同上"，跳过 */
    private static final int MIN_PARAGRAPH = 20;

    /** 堆栈/报错特征：命中任一条就认为"贴了报错原文" */
    private static final List<String> STACK_MARKERS = List.of(
            "traceback (most recent call last)",
            "exception in thread",
            "caused by:",
            "stack trace",
            "stacktrace",
            "panic:",
            "goroutine ",
            "segmentation fault",
            "core dumped",
            "at java.",
            "at com.",
            "at org.springframework",
            "typeerror:",
            "referenceerror:",
            "syntaxerror:",
            "modulenotfounderror",
            "importerror",
            "npm err!",
            "error ts",
            "assertionerror",
            "error:",
            "错误信息",
            "报错",
            "堆栈");

    /**
     * 堆栈的"结构特征"：真实堆栈有固定排版，光靠关键词会把"我遇到一个 error"也算成堆栈。
     * 这几个正则认的是"行首缩进的调用帧 / 报错头 / 内存地址"，命中一个就是真贴了堆栈。
     */
    private static final Pattern STACK_PATTERN = Pattern.compile(
            "(?im)^\\s*at [\\w$.<>/\\-]+\\(?[^\\n]*\\)?$"
                    + "|(?m)^\\s*File \"[^\"]+\", line \\d+"
                    + "|(?m)^\\s*(?:TypeError|ValueError|RuntimeError|ReferenceError|AssertionError|SyntaxError|ImportError|ModuleNotFoundError|panic)\\b"
                    + "|(?m)^\\s*0x[0-9a-fA-F]{6,}");

    /** 复现特征：命中任一条就认为"写了怎么复现" */
    private static final List<String> REPRO_MARKERS = List.of(
            "steps to reproduce",
            "to reproduce",
            "how to reproduce",
            "reproduction",
            "repro steps",
            "expected behavior",
            "expected behaviour",
            "expected result",
            "actual behavior",
            "actual behaviour",
            "actual result",
            "reproduced",
            "复现步骤",
            "复现方式",
            "重现步骤",
            "如何复现",
            "预期结果",
            "实际结果",
            "复现环境");

    /** 修复动词：出现在 Issue 编号前面时，说明 PR 自报"我修了它" */
    private static final List<String> FIX_KEYWORDS = List.of(
            "fix", "fixes", "fixed", "close", "closes", "closed",
            "resolve", "resolves", "resolved", "修复", "解决", "fixes:");

    /** 根因线索词：评论里出现这些词，多半在解释原因 */
    private static final List<String> CAUSE_KEYWORDS = List.of(
            "because", "root cause", "the reason", "caused by", "due to", "happens when",
            "the issue is", "the problem is", "原因是", "因为", "导致", "问题在于");

    /** #123 形式的 Issue 引用 */
    private static final Pattern ISSUE_REF = Pattern.compile("#(\\d{1,6})");

    /** 反引号里的路径，或看起来像文件的 token（src/foo/Bar.java） */
    private static final Pattern CODE_PATH = Pattern.compile(
            "`([^`\\n]{3,120})`|\\b([A-Za-z0-9_./-]+\\.(?:java|kt|py|js|ts|tsx|jsx|go|rs|c|cc|cpp|h|rb|php|cs|sh|yml|yaml|json|toml|md))\\b");

    private IssueText() {
    }

    /** 正文是否为"有内容的正文"：去掉模板和代码块后还剩多少字 */
    public static int meaningfulLength(String body) {
        if (body == null || body.isBlank()) {
            return 0;
        }
        return clean(body).length();
    }

    public static boolean hasStackTrace(String text) {
        if (text == null || text.isBlank()) {
            return false;
        }
        // 关键词先粗筛，再用结构正则确认"确实有堆栈排版"，两级都过才算有堆栈
        return containsAny(text, STACK_MARKERS) || STACK_PATTERN.matcher(text).find();
    }

    public static boolean hasReproSteps(String text) {
        return containsAny(text, REPRO_MARKERS);
    }

    public static boolean hasFixKeyword(String text) {
        return containsAny(text, FIX_KEYWORDS);
    }

    /**
     * 清理正文：去掉 HTML 注释（Issue 模板残留）、去掉勾选清单行、压缩连续空行。
     * <p>
     * 为什么要清：GitHub Issue 模板会带一大堆 "### Describe the bug" / "- [ ] I have searched"，
     * 不清的话"正文长度"和"问题现象"都会被模板撑满，摘要读起来全是空话。
     */
    public static String clean(String body) {
        if (body == null) {
            return "";
        }
        String text = body
                .replaceAll("(?s)<!--.*?-->", " ")          // HTML 注释
                .replaceAll("(?m)^\\s*-\\s*\\[[ xX]]\\s.*$", " ")  // 勾选清单
                .replaceAll("(?m)^\\s*#{1,6}\\s*$", " ")     // 空标题行
                .replaceAll("[ \\t]+", " ")
                .replaceAll("(?m)^\\s+$", "")
                .replaceAll("\\n{3,}", "\n\n");
        return text.trim();
    }

    /**
     * 取正文第一段（到空行为止）作为"问题现象"。
     * <p>
     * 第一段是作者最先写的部分，信息密度最高；后面的日志、截图、环境信息不适合做摘要。
     * <p>
     * 但 Issue 模板的第一段经常只是个标题（"### Host OS"）：直接用会把摘要写成标题，
     * 所以按"有效字数 ≥ MIN_PARAGRAPH"往后找第一段真正有内容的，全都不够长才退回第一段。
     */
    public static String firstParagraph(String body, int max) {
        String text = clean(body);
        if (text.isEmpty()) {
            return "";
        }
        String firstBlock = null;
        for (String block : text.split("\n\n")) {
            // 去标题符号、把段内换行压成空格：模板段常是 "标题\n- 值\n- 值"
            String candidate = block.replaceAll("(?m)^\\s*#{1,6}\\s*", "")
                    .replaceAll("\\s*\\n\\s*", " ")
                    .strip();
            if (candidate.isEmpty()) {
                continue;
            }
            if (firstBlock == null) {
                firstBlock = candidate;
            }
            if (candidate.length() >= MIN_PARAGRAPH) {
                return truncate(candidate, max);
            }
        }
        return truncate(firstBlock == null ? "" : firstBlock, max);
    }

    /** 截断到 max 字符，截断时补省略号，不切在半个词中间（粗略按字符切，够用） */
    public static String truncate(String text, int max) {
        if (text == null) {
            return null;
        }
        String t = text.strip();
        return t.length() <= max ? t : t.substring(0, max) + "…";
    }

    /** 把 #123 全部提取出来（去重、保序），用于 Issue↔PR 关联 */
    public static Set<Integer> issueRefs(String text) {
        Set<Integer> refs = new LinkedHashSet<>();
        if (text == null || text.isBlank()) {
            return refs;
        }
        Matcher m = ISSUE_REF.matcher(text);
        while (m.find()) {
            refs.add(Integer.parseInt(m.group(1)));
        }
        return refs;
    }

    /**
     * 从文本里抽"像代码路径"的片段：优先反引号内容，其次带源码后缀的 token。
     * 只保留含 "/" 或是已知源码后缀的，避免把 "v1.2.3" 这种版本号当路径。
     */
    public static List<String> codePaths(String text) {
        List<String> paths = new ArrayList<>();
        if (text == null || text.isBlank()) {
            return paths;
        }
        Matcher m = CODE_PATH.matcher(text);
        while (m.find()) {
            String candidate = m.group(1) != null ? m.group(1) : m.group(2);
            if (candidate == null) {
                continue;
            }
            String c = candidate.trim();
            boolean looksLikePath = c.contains("/") || c.matches(".*\\.(java|kt|py|js|ts|tsx|jsx|go|rs|c|cc|cpp|h|rb|php|cs|sh)$");
            // 过滤 URL、域名、纯版本号：这些也有 "/" 或后缀，但不是文件路径
            if (!looksLikePath || c.startsWith("http") || c.contains("://") || c.matches("^v?\\d+(\\.\\d+)+$")) {
                continue;
            }
            if (!paths.contains(c)) {
                paths.add(c);
            }
        }
        return paths;
    }

    /** 取路径的前两级目录作为"涉及模块"，如 src/server/api.ts → src/server */
    public static String moduleOf(String path) {
        if (path == null || path.isBlank()) {
            return null;
        }
        String normalized = path.replace('\\', '/');
        while (normalized.startsWith("./")) {
            normalized = normalized.substring(2);
        }
        String[] parts = normalized.split("/");
        if (parts.length <= 1) {
            // 没有目录层级，就返回文件名本身（比如 pom.xml、package.json）
            return parts[0];
        }
        int take = Math.min(2, parts.length - 1);
        return String.join("/", java.util.Arrays.copyOfRange(parts, 0, take));
    }

    /** 找包含根因线索词的那一句，作为"根因"候选原文 */
    public static String findCauseSentence(String text, int max) {
        return findSentenceWith(text, CAUSE_KEYWORDS, max);
    }

    /** 在文本里找第一句包含任一关键词的句子（按句号/换行切句） */
    public static String findSentenceWith(String text, List<String> keywords, int max) {
        String cleaned = clean(text);
        if (cleaned.isEmpty()) {
            return null;
        }
        String[] sentences = cleaned.split("(?<=[.!?。！？])\\s|\\n");
        for (String sentence : sentences) {
            String s = sentence.strip();
            if (s.length() < 8) {
                continue;
            }
            String lower = s.toLowerCase(Locale.ROOT);
            for (String kw : keywords) {
                if (lower.contains(kw)) {
                    return truncate(s, max);
                }
            }
        }
        return null;
    }

    /**
     * 问题类型归类。
     * <p>
     * 顺序有意义：先判断"最具体的"（依赖、构建），再判断"最泛的"（运行时）。
     * 反过来的话，一句 "ImportError 导致无法启动" 会被"运行时异常"抢走，
     * 而它本质是依赖问题——先具体后笼统才能分准。
     */
    public static ProblemType classify(String title, String body) {
        String text = ((title == null ? "" : title) + "\n" + (body == null ? "" : body))
                .toLowerCase(Locale.ROOT);

        if (containsAny(text, List.of("dependency", "dependencies", "npm install", "pip install", "yarn add",
                "module not found", "modulenotfounderror", "importerror", "版本冲突", "依赖", "安装失败",
                "peer dependency", "lockfile", "gradle", "maven"))) {
            return ProblemType.DEPENDENCY;
        }
        if (containsAny(text, List.of("compile", "compiler", "build fail", "build error", "webpack", "vite",
                "tsc ", "typescript error", "error ts", "打包失败", "编译", "构建失败", "docker build"))) {
            return ProblemType.BUILD;
        }
        if (containsAny(text, List.of("config", "configuration", "env ", ".env", "yml", "yaml", "setting",
                "环境变量", "配置", "配置文件", "not configured"))) {
            return ProblemType.CONFIG;
        }
        if (containsAny(text, List.of("slow", "performance", "memory leak", "leak", "oom", "out of memory",
                "timeout", "high cpu", "卡顿", "性能", "内存泄漏", "超时", "很慢"))) {
            return ProblemType.PERFORMANCE;
        }
        if (containsAny(text, List.of("database", "mysql", "postgres", "sql ", "migration", "数据", "数据库",
                "迁移", "schema"))) {
            return ProblemType.DATA;
        }
        if (containsAny(text, List.of("api ", "endpoint", "request failed", "response", "http 4", "http 5",
                "401", "403", "429", "接口", "请求失败"))) {
            return ProblemType.API;
        }
        if (hasStackTrace(text)) {
            return ProblemType.RUNTIME_ERROR;
        }
        return ProblemType.OTHER;
    }

    /** 大小写不敏感的关键词命中 */
    private static boolean containsAny(String text, List<String> keywords) {
        if (text == null || text.isEmpty()) {
            return false;
        }
        String lower = text.toLowerCase(Locale.ROOT);
        for (String kw : keywords) {
            if (lower.contains(kw)) {
                return true;
            }
        }
        return false;
    }
}