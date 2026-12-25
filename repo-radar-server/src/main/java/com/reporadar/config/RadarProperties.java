package com.reporadar.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * 项目自定义配置，统一挂在 radar.* 下。
 */
@Data
@ConfigurationProperties(prefix = "radar")
public class RadarProperties {

    private GitHub github = new GitHub();
    private Llm llm = new Llm();
    private Pipeline pipeline = new Pipeline();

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
}
