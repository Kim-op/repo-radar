package com.reporadar.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.List;

/**
 * 项目自定义配置，统一挂在 radar.* 下。
 */
@Data
@ConfigurationProperties(prefix = "radar")
public class RadarProperties {

    private GitHub github = new GitHub();
    private Llm llm = new Llm();
    private Pipeline pipeline = new Pipeline();
    private Collect collect = new Collect();
    private Clean clean = new Clean();
    private Score score = new Score();
    private IssueCase issueCase = new IssueCase();
    private Article article = new Article();
    private Shelf shelf = new Shelf();

    /** GitHub 只读接口配置（红线：不允许任何写操作） */
    @Data
    public static class GitHub {
        private String baseUrl = "https://api.github.com";
        private String token = "";
        private Duration timeout = Duration.ofSeconds(10);
        /** 失败重试次数（不含首次），只对 429 和 5xx 重试 */
        private int maxRetry = 2;
    }

    /** 大模型接入配置，按 OpenAI 兼容协议，可切换供应商 */
    @Data
    public static class Llm {
        private String baseUrl = "";
        private String apiKey = "";
        private String model = "";
        private Duration timeout = Duration.ofSeconds(60);
        private int maxRetry = 2;
    }

    /** 每日流水线参数 */
    @Data
    public static class Pipeline {
        /** 每日候选数量 */
        private int candidateSize = 50;
        /** 每日入选数量 */
        private int selectCount = 10;
        /** 拉取近 N 天的 Issue */
        private int issueDays = 30;
        /** 每个项目最多生成几个排障案例 */
        private int casePerRepo = 3;
        /** 每日流水线触发时间，默认早上 7 点 */
        private String cron = "0 0 7 * * ?";

        /**
         * 一键出刊总开关。
         * true = 定时任务跑整条链（M1→M2→M3→M5→M4→M8 发布），也就是"不用人守着"；
         * false = 定时任务只跑 M1 采集，后面五步照旧手动，也就是改造前的老行为。
         * <p>
         * 两个定时任务用 {@code @ConditionalOnProperty} 互斥注册，所以任何时刻只有一个 cron 在跑，
         * 不会出现"整链和单采集同时开跑、抢同一批候选"的重复采集。
         */
        private boolean chainEnabled = true;

        /** 整链跑完是否自动发布当天刊期。false = 停在待审，交给审核后台人工发 */
        private boolean chainAutoPublish = true;

        /** 整链里 M4 是否强制重新生成。false = 已有卡片跳过（省 token）；true = 全部重写 */
        private boolean chainForceArticle = false;

        /** 候选渠道 A：近 N 天新建的仓库 */
        private int collectNewDays = 30;
        /** 候选渠道 B：近 N 天有推送的仓库 */
        private int collectActiveDays = 7;
        /** 候选渠道 B 的最低 Star 门槛，避免抓到没人用的仓库 */
        private int minStarActive = 500;
    }

    /**
     * 采集渠道参数（M1 的"三档配额"补丁）。
     * <p>
     * 为什么单独抽一个配置类而不是塞进 Pipeline：
     * Pipeline 里的 candidateSize / cron 是"每天跑多少、几点跑"，属于流水线节奏；
     * 这里全是"候选池怎么捞"，属于采集策略。两件事分开，调策略时不会误碰节奏。
     * <p>
     * 开关 {@code enabled}：关闭时完全走原来的"两条渠道 + 各取一半"逻辑，代码不动、行为不变。
     * 也就是说这套改造**只靠改配置就能开和关**，不需要改代码、不需要回滚提交。
     */
    @Data
    public static class Collect {
        /** 三档配额总开关：false = 回到原来的两渠道采集（老逻辑完整保留） */
        private boolean triTierEnabled = true;

        /** 第一档"当日/最新新建"：近 N 天创建的仓库，默认 2 天（含当天，避免时区导致当天为空） */
        private int newDays = 2;
        /** 第二档"本周新建"：近 N 天创建，默认 7 天 */
        private int weekDays = 7;
        /** 第三档"活跃老项目"：近 N 天有推送，默认 30 天 */
        private int activeDays = 30;

        /** 第一档配额（条） */
        private int quotaNew = 20;
        /** 第二档配额（条） */
        private int quotaWeek = 15;
        /** 第三档配额（条） */
        private int quotaActive = 15;
    }

    /** 清洗去重参数（M2）。阈值全部可配，是为了调参时不用改代码、不用重新编译 */
    @Data
    public static class Clean {
        /**
         * 规则版本号，随清洗结果一起落库。
         * 改任何规则或阈值都要改这个版本号——半年后要回答"这个仓库当时为什么没入选"，
         * 靠的就是"当时用的是哪一版规则"，否则只能靠猜。
         */
        private String ruleVersion = "CLEAN_V1";
        /** 超过这个天数没推送就视为停更。用天数而不是绝对日期，换环境/回放历史数据都不用改 */
        private int staleDays = 180;
        /** Star 低于这个数视为空壳，连"有人关注"这一关都没过 */
        private int minStar = 1000;
        /** 描述短于这个长度、且没有主页，判定为信息量不足 */
        private int minDescriptionLength = 20;
        /** 营销描述只有在 Star 低于这个值时才算营销号：大项目描述里出现宣传语是常态 */
        private int marketingStarCeiling = 1000;
        /** 机器人账号后缀，命中即拒。用列表配置而不是写死，是因为 GitHub 上这类账号会不断冒新的 */
        private List<String> botSuffixes = List.of("[bot]", "-bot", "_bot");
        /** 已知的自动化账号名单，精确匹配 owner_login（小写比较） */
        private List<String> botLogins = List.of("github-actions", "dependabot", "renovate", "greenkeeper", "pull");
        /** 营销引流词，只在描述里出现才算，不做全文扫 README（M2 还没拉 README） */
        private List<String> marketingKeywords = List.of(
                "加微信", "扫码", "免费领取", "限时优惠", "私信", "代做", "接单",
                "coupon code", "discount code", "promo code", "buy now");
    }

    /**
     * 评分筛选参数（M3）。
     * <p>
     * 这里只放"运营会想调的旋钮"：三个维度的权重、风险扣分上限、规则版本。
     * 各维度内部的判档（比如"停更 30 天算几分"）不放进配置——
     * 那些是评分口径的一部分，改它等于换了一套评分模型，本来就必须升版本号，
     * 放在代码里跟着版本一起走，看代码就知道当前版本到底怎么算，不用回头翻 yml。
     */
    @Data
    public static class Score {
        /** 规则版本，随评分结果落库。权重一改就必须改版本号，否则新旧结果混在一张表里没法比 */
        private String ruleVersion = "SCORE_V1";

        /** 热度权重。默认 0.40，对应需求分析里"总分 = 热度×40% + 健康×25% + 学习×35% − 风险" */
        private double heatWeight = 0.40;
        /** 健康权重 0.25 */
        private double healthWeight = 0.25;
        /** 学习权重 0.35 */
        private double learningWeight = 0.35;

        /**
         * 风险扣分上限。
         * 必须封顶：几条扣分项叠起来能把高分仓库直接打成负数，
         * 那种结果没有信息量，还会让排序失真。封顶后风险只是"压一压"，不会一票否决
         * （真正的一票否决在 M2 清洗里，比如无 License 直接剔除）。
         */
        private int maxRiskPenalty = 40;
    }

    /**
     * 排障分析参数（M5）。
     * <p>
     * 这里放的全是"配额旋钮"：每个仓库拉多少 Issue、每条 Issue 拉多少评论、拉多少 PR/Commit。
     * 因为 M5 是全程唯一"按条数烧 API 配额"的模块，调这几个数就直接决定跑一次要多久、吃多少配额，
     * 必须能在不改代码的情况下压下来（GitHub 核心端点限额 5000 次/小时）。
     * <p>
     * 判档口径（什么算有堆栈、什么算 STRONG）故意不放进配置：
     * 那是"规则本身"，改它等于换了一套证据标准，应该改 ruleVersion 而不是悄悄调个数字。
     */
    @Data
    public static class IssueCase {
        /** 规则版本，跟着案例一起落库；判定口径一变就必须换版本号 */
        private String ruleVersion = "CASE_V1";

        /** 每个仓库拉多少条 Issue（按最近更新倒序）。默认 30：够覆盖一个月内的讨论，又不会一次吃太多配额 */
        private int issuePerRepo = 30;

        /** 每条候选 Issue 拉多少条评论。默认 20：超过 20 条还看不出结论的，本身就不适合做案例 */
        private int commentPerIssue = 20;

        /** 每个仓库拉多少条 PR。默认 20：只关心"最近谁在修东西" */
        private int prPerRepo = 20;

        /** 每个仓库拉多少条 Commit。默认 20：PR 的合并提交必然在最近的提交里 */
        private int commitPerRepo = 20;

        /**
         * 每仓库最终成案数量。默认 3，和验收标准「每个入选项 2~3 个案例」对齐。
         * 注意它和 pipeline.case-per-repo 是两个用途：那个是流水线级的总量口径，
         * 这个是本模块的成案上限，M5 以本配置为准（yml 里覆盖同一个值保持一致）。
         */
        private int casePerRepo = 3;

        /**
         * 候选池倍数：粗排时按"成案数 × 倍数"挑 Issue 去拉评论。
         * 为什么要放大：粗排只看正文，看不到评论里的报错，
         * 放大 2 倍能把"正文一般但评论里有干货"的样本捞回来；再大就纯浪费配额了。
         */
        private int candidateMultiplier = 2;
    }

    /**
     * 项目卡生成参数（M4）。
     * <p>
     * 模型连接参数（base-url / api-key / model / timeout）在 {@link Llm} 里，
     * 这里只放"生成流程"的旋钮：喂多少证据、打回后重写几轮。
     * Prompt 版本号故意不放配置：它是代码里的常量（PromptTemplates 里的 WRITER_V1/CRITIC_V1），
     * 改 Prompt 必须改代码并走提交，避免"yml 里悄悄换了提示词，历史案例对不上版本"。
     */
    @Data
    public static class Article {
        /** Critic 打回后，Writer 带着意见重写的最大轮数（不含第一次）。1 = 最多写两轮、评两次 */
        private int reviseRounds = 1;

        /** 喂给 Writer 的 M5 案例条数上限（按证据等级排序后的前 N 条） */
        private int caseLimit = 3;

        /** 证据包总字符上限，超了截断，防止 token 爆炸（DeepSeek 按 token 计费） */
        private int evidenceCharLimit = 6000;

        /** 单个案例引用原文的最大字符数，避免一条长评论把证据包撑爆 */
        private int quoteCharLimit = 300;

        /** 生成后是否直接置为 APPROVED（默认 false：必须 Critic 通过才 APPROVED，且 M4 永不 PUBLISHED） */
        private boolean autoApprove = false;

        /**
         * 卡片「速读三条」总开关（WRITER_V2 起产出的 quickRead）。
         * <p>
         * true：生成时要求模型给 3 条短句，落 rr_repo_article.quick_read_json，首页卡片与详情页直接展示；
         * false：不再落库，且读接口一律返回空数组（前端整块不渲染）——想退回"卡片只有一句话"的老样子，
         * 改 yml 重启即可，不用清库、不用改代码。库里的旧值保留，改回 true 立刻恢复。
         * <p>
         * 注意：Prompt 版本不因这个开关分叉（仍记 WRITER_V2）。一卡只多约 60 token，
         * 不值得为省这点 token 再维护一套 "不带速读" 的提示词版本。
         */
        private boolean quickReadEnabled = true;
    }

    /**
     * 我的书架（读者侧视图，挂在 M7 的标记数据上）。
     * <p>
     * 只有一个开关，是为了"能退回去"：关掉之后接口返回 enabled=false、前端隐藏入口入口，
     * 库里的反馈数据一行不动——用户过几天又想看，改回 true 即可，不用重新标。
     */
    @Data
    public static class Shelf {
        /** 书架总开关：false = 入口隐藏、接口只回 enabled=false，不查库 */
        private boolean enabled = true;

        /** 是否把「不感兴趣」也摆成一栏：默认 false（那是"别再推给我"，不是"我留着要看的"） */
        private boolean showNotInterested = false;
    }

}
