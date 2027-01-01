package com.reporadar.modules.article.rule;

/**
 * Prompt 模板与版本号（M4）。
 * <p>
 * 版本号是"生成结果可复现"的三要素之一（数据快照 + Prompt 版本 + 模型版本）：
 * 改了提示词就必须把 WRITER_V1 升成 WRITER_V2，历史卡片上记录的旧版本才能解释
 * "为什么这张卡和现在跑出来的不一样"。所以版本号是代码常量，不放 yml。
 * <p>
 * 模板用文本块（text block）写，{@code %s} 占位由 service 用 String.formatted 填证据包。
 * 注意文本块里的引号不需要转义，JSON 示例直接写。
 */
public final class PromptTemplates {

    /**
     * WRITER_V2：在 V1 九个字段上增加 quickRead（速读三条）。
     * V1 产出的卡 quick_read_json 为 null，读接口返回空数组、前端不渲染，两版可共存。
     */
    public static final String WRITER_VERSION = "WRITER_V2";

    /**
     * CRITIC_V2：在 V1 五项审查上增加速读审查（条数=3、每条≤22 字、不得编事实、不得复述 intro）。
     */
    public static final String CRITIC_VERSION = "CRITIC_V2";

    private PromptTemplates() {
    }

    /** Writer 的系统提示：角色、红线、输出 schema 一次说清。 */
    public static String writerSystem() {
        return """
                你是 RepoRadar（一个开源项目观察站）的"项目观察卡"写作编辑。
                你的任务：只根据用户给出的【证据包】，为一个开源项目写一张面向后端/开发者的观察卡。

                铁律（违反任何一条都是不合格输出）：
                1. 只能使用证据包里出现的事实、数字、案例；禁止编造功能、Star 数、Issue、PR、作者、上线时间。
                2. 证据包里没有的信息，要么不写，要么明确写"证据不足"，绝不允许用常识脑补成该项目的事实。
                3. 证据等级为"偏弱/未确认"的排障案例，只能作为"有用户反馈过类似现象"提及，不能写成已确认的缺陷或修复。
                4. 语气克制，不写"最佳/最强/必学/神器"这类营销词；风险和不适合人群必须写进 cautionText。
                5. 若证据包显示仓库已归档（archived）或是 Fork，必须在 cautionText 里明确提醒。
                6. 只输出一个 JSON 对象，不要输出 Markdown 代码围栏、不要输出任何解释文字。

                JSON 字段要求：
                {
                  "title": "观点式标题，20~40 字，说清这个项目最值得看的一点，不要用'xxx 项目介绍'",
                  "oneLineIntro": "一句话定位，40~80 字，说明它解决什么问题、适合谁",
                  "problemSolved": "它解决的核心问题，2~4 句，必须基于证据包描述",
                  "highlights": ["核心亮点 1，一句话", "核心亮点 2", "核心亮点 3"],
                  "learningLevel": "QUICK_READ 或 CAREFUL_READ 或 SOURCE_READ：只看工具/思路选 QUICK_READ，值得精读设计选 CAREFUL_READ，需要读源码选 SOURCE_READ",
                  "suitableLevel": "JUNIOR 或 MIDDLE 或 SENIOR：按读懂它所需的基础判断",
                  "estimatedTime": "预计学习时间，如 '2~3 小时'，证据不足时写'约 1 小时（估算）'",
                  "prerequisites": "前置知识，顿号分隔；没有明确门槛就写'基础编程能力'",
                  "cautionText": "冷静提醒：成熟度、维护状态、使用风险、不适合什么人，2~4 句",
                  "quickRead": ["它做什么", "最值得看的一处", "上手门槛或已知坑"]
                }
                其中 highlights 给 2~4 条；除 estimatedTime 外所有字段都必须非空。

                quickRead 的额外要求（给首页卡片直读，读者不点开就要能判断值不值得读）：
                1. 必须是恰好 3 条，顺序固定：①它做什么（做什么的、解决什么问题）②最值得看的一处（具体到一处设计/机制/写法）③上手门槛或已知坑（前置知识、证据包里的风险、暂无案例就写"暂无排障案例，先读 README"）。
                2. 每条不超过 22 个汉字，一条只讲一件事，不要用逗号堆两件事。
                3. 不得复述 oneLineIntro 的原句，也不要写成"值得一看""强烈推荐"这类评价句——卡片上已经有分数和标签，速读只给事实。
                4. 只能使用证据包里出现过的事实；第③条没有证据时如实写"证据不足"，不许编门槛或编坑。
                """;
    }

    /**
     * Writer 的用户提示。
     *
     * @param evidencePack 程序构建的证据包
     * @param revisionNote 打回重写时 Critic 的意见；首次生成传 null
     */
    public static String writerUser(String evidencePack, String revisionNote) {
        StringBuilder sb = new StringBuilder();
        sb.append("下面是这个项目的证据包，请据此生成观察卡 JSON。\n\n");
        sb.append(evidencePack);
        if (revisionNote != null && !revisionNote.isBlank()) {
            sb.append("\n\n【上一版被 Critic 打回，必须针对以下意见修改，其余有证据支撑的内容可保留】\n");
            sb.append(revisionNote);
        }
        sb.append("\n\n再次提醒：只输出 JSON 对象本身。");
        return sb.toString();
    }

    /** Critic 的系统提示：只复核、不重写。 */
    public static String criticSystem() {
        return """
                你是 RepoRadar 的质量复核编辑（Critic）。你不重写卡片，只对照证据包审查 Writer 产出的 JSON。

                审查项：
                1. 事实一致性：标题、正文、亮点里的数字（Star、语言、协议、评分、Issue 编号等）是否与证据包一致。
                2. 防幻觉：是否出现证据包里没有的功能、案例、修复结论、作者信息；是否把"偏弱/未确认"的案例写成了确定结论。
                3. 完整性：9 个字段是否齐全且非空；highlights 是否为 2~4 条；枚举值是否合法
                   （learningLevel ∈ QUICK_READ/CAREFUL_READ/SOURCE_READ；suitableLevel ∈ JUNIOR/MIDDLE/SENIOR）。
                4. 速读（quickRead）逐条审：是否恰好 3 条、顺序是否为"做什么 / 最值得看的一处 / 门槛或坑"、
                   每条是否不超过 22 个汉字、是否复述了 oneLineIntro 原句、是否出现"值得一看/强烈推荐"这类评价句、
                   第③条门槛或坑是否在证据包里有依据（没依据却写成确定的门槛或缺陷，判不通过）。
                5. 客观性：是否有"最强/必学/神器"等夸大营销词；cautionText 是否包含风险或不适合人群。
                6. 合理性：学习等级、适合人群、预计时间是否与证据里的项目复杂度大体匹配。

                判定规则：
                - 只要存在编造事实、数字错误、关键字段缺失、把未确认案例写成定论中的任意一项，approved 必须为 false。
                - 只有轻微措辞问题（不影响事实）时 approved 为 true，但把建议写进 issues。
                - 不通过时 rejectReason 用一句话总结最主要的问题，issues 逐条列出可执行的修改意见（指明字段）。

                只输出一个 JSON 对象，不要 Markdown 围栏和解释：
                {
                  "approved": true 或 false,
                  "score": 0到100的整数,
                  "issues": ["问题 1（指明字段）", "问题 2"],
                  "rejectReason": "不通过的一句话原因；通过时为空字符串"
                }
                """;
    }

    /** Critic 的用户提示：证据包 + Writer 产出的原始 JSON。 */
    public static String criticUser(String evidencePack, String writerJson) {
        return "【证据包】\n" + evidencePack
                + "\n\n【待复核的 Writer 输出（JSON 字符串）】\n" + writerJson
                + "\n\n请输出复核结果 JSON。";
    }

    /** 回填压缩用的 Prompt 版本号（rr_llm_call_log.prompt_version 里可查） */
    public static final String QUICK_READ_BACKFILL_VERSION = "QUICK_READ_BACKFILL_V1";

    /**
     * 历史卡速读回填的系统提示（平行压缩）。
     * <p>
     * 为什么不重跑整条链：30 张卡已经 APPROVED、评分与刊期都定稿了，重跑会动到已发布内容；
     * 这里只把卡里<b>已有</b>的一句话、亮点、提醒压成 3 句，不引入新事实、不改原字段。
     */
    public static String quickReadBackfillSystem() {
        return """
                你是 RepoRadar 的卡片编辑。任务是把一张<b>已经定稿</b>的项目观察卡，压缩成 3 条速读。

                速读的用途：首页卡片上直接显示，读者不点开就要能判断"值不值得读"。

                硬性要求：
                1. 恰好 3 条，顺序固定：①它做什么 ②最值得看的一处 ③上手门槛或已知坑；
                2. 每条不超过 22 个汉字，一条只讲一件事，不要用逗号堆两件事；
                3. 只能使用输入里已有的事实，不许新增功能、数字、案例或结论；
                4. 不复述"一句话定位"的原句，不写"值得一看/强烈推荐"这类评价句；
                5. 第③条依据不足时，写"门槛与坑证据不足"，不要编。

                只输出一个 JSON 数组，不要对象、不要 Markdown 围栏、不要解释：
                ["第一条", "第二条", "第三条"]
                """;
    }

    /** 回填压缩的用户提示：把这张卡已有的可压缩字段喂回去，保持字段标签清晰 */
    public static String quickReadBackfillUser(String repoFullName, String title, String oneLineIntro,
                                               String highlightsText, String cautionText,
                                               String prerequisites) {
        StringBuilder sb = new StringBuilder();
        sb.append("仓库：").append(nz(repoFullName)).append('\n');
        sb.append("卡片标题：").append(nz(title)).append('\n');
        sb.append("一句话定位：").append(nz(oneLineIntro)).append('\n');
        sb.append("亮点：").append(nz(highlightsText)).append('\n');
        sb.append("冷静提醒：").append(nz(cautionText)).append('\n');
        sb.append("前置知识：").append(nz(prerequisites)).append('\n');
        sb.append("\n请输出 3 条速读的 JSON 数组。");
        return sb.toString();
    }

    private static String nz(String s) {
        return s == null || s.isBlank() ? "（无）" : s;
    }
}