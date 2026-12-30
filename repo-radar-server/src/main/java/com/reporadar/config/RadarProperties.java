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
    private Clean clean = new Clean();
    private Score score = new Score();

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

        /** 候选渠道 A：近 N 天新建的仓库 */
        private int collectNewDays = 30;
        /** 候选渠道 B：近 N 天有推送的仓库 */
        private int collectActiveDays = 7;
        /** 候选渠道 B 的最低 Star 门槛，避免抓到没人用的仓库 */
        private int minStarActive = 500;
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

}
