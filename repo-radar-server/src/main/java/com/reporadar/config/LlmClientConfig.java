package com.reporadar.config;

import dev.langchain4j.model.openai.OpenAiChatModel;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/**
 * 大模型客户端配置（M4）。
 * <p>
 * 用 LangChain4j 的 OpenAI 兼容客户端接 DeepSeek：DeepSeek 的 /chat/completions
 * 与 OpenAI 协议一致，所以 base-url 指向 https://api.deepseek.com 即可，
 * 将来换通义/Kimi/本地 Ollama，只改 application-local.yml 里的 base-url + model + key，
 * 业务代码一行不动。
 * <p>
 * 这里不引入 langchain4j 的 Spring Boot Starter 自动装配：
 * 模型参数全部来自项目自己的 RadarProperties（radar.llm.*），配置来源只有一处，
 * 也避免 starter 再绑一套 langchain4j.* 配置造成"两个地方配 key"。
 */
@Configuration
public class LlmClientConfig {

    @Bean
    public OpenAiChatModel openAiChatModel(RadarProperties props) {
        RadarProperties.Llm llm = props.getLlm();

        Duration timeout = llm.getTimeout() == null ? Duration.ofSeconds(60) : llm.getTimeout();

        return OpenAiChatModel.builder()
                // DeepSeek 兼容 OpenAI 协议；base-url 不带 /v1 也可以，SDK 会拼 /chat/completions
                .baseUrl(llm.getBaseUrl())
                // key 没配时给一个占位值，保证 Spring 容器能启动；真正调用会在网关里记 FAILED 日志，
                // 而不是让整个应用因为"没配 key"起不来（M1/M3/M5 不依赖模型，应能独立运行）
                .apiKey(llm.getApiKey() == null || llm.getApiKey().isBlank()
                        ? "missing-api-key" : llm.getApiKey())
                .modelName(llm.getModel())
                .timeout(timeout)
                // 重试次数用配置：模型网关偶发 429/5xx 时 SDK 内部重试，
                // 但每一次"逻辑调用"只在 rr_llm_call_log 落一行（重试细节在 SDK 日志里）
                .maxRetries(llm.getMaxRetry())
                .logRequests(false)
                .logResponses(false)
                .build();
    }
}