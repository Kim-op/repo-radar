package com.reporadar.modules.article.llm;

import com.reporadar.config.RadarProperties;
import com.reporadar.modules.article.entity.RrLlmCallLog;
import com.reporadar.modules.article.mapper.RrLlmCallLogMapper;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatLanguageModel;
import dev.langchain4j.model.chat.response.ChatResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 大模型调用网关：M4 所有模型调用的唯一出口。
 * <p>
 * 为什么不让 service 直接用 OpenAiChatModel：
 * 贯穿规则要求"所有外部调用有超时、重试上限、日志落表"。把"计时 + token 解析 +
 * 成功/失败落 rr_llm_call_log + 异常转译"收在这一个类里，service 只负责业务编排，
 * 而且能保证 Writer、Critic、打回重写的<b>每一次</b>调用都不会漏日志。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LlmGateway {

    /** 失败原因落库时的最大长度（rr_llm_call_log.error_message 是 varchar(2000)） */
    private static final int ERROR_MAX = 1900;
    /** 输入/输出落库的保护长度：mediumtext 能装 16MB，这里只防异常超长 Prompt 把日志表撑爆 */
    private static final int TEXT_MAX = 200_000;

    /**
     * 依赖接口而不是 OpenAiChatModel 具体类：
     * 生产环境注入 LlmClientConfig 里的 OpenAiChatModel（它实现了该接口）；
     * 集成测试可以用 Mockito 替身注入，不发真实网络请求也能验证编排逻辑。
     */
    private final ChatLanguageModel chatModel;
    private final RrLlmCallLogMapper callLogMapper;
    private final RadarProperties props;

    /** 一次调用的结果：文本 + token 用量 + 耗时，供 service 落卡片和汇总 */
    public record ChatResult(String text, Integer promptTokens, Integer completionTokens,
                             Integer totalTokens, String modelName, long latencyMs) {
    }

    /**
     * 同步调用一次 Chat Completion，并落一条调用日志。
     *
     * @param roleType      WRITER / CRITIC
     * @param promptVersion Prompt 版本（WRITER_V1 / CRITIC_V1）
     * @param traceId       同一张卡的多次调用共用（含打回重写）
     * @param systemPrompt  系统提示
     * @param userPrompt    用户提示（证据包 + 指令）
     */
    public ChatResult chat(String roleType, String promptVersion, String traceId,
                           String systemPrompt, String userPrompt) {
        long start = System.currentTimeMillis();
        String provider = provider();
        String configuredModel = props.getLlm().getModel();

        List<ChatMessage> messages = List.of(
                SystemMessage.from(systemPrompt),
                UserMessage.from(userPrompt));

        try {
            ChatResponse response = chatModel.chat(messages);
            long cost = System.currentTimeMillis() - start;
            String text = response.aiMessage() == null ? "" : response.aiMessage().text();

            Integer promptTokens = null;
            Integer completionTokens = null;
            Integer totalTokens = null;
            String modelName = configuredModel;
            if (response.tokenUsage() != null) {
                promptTokens = response.tokenUsage().inputTokenCount();
                completionTokens = response.tokenUsage().outputTokenCount();
                totalTokens = response.tokenUsage().totalTokenCount();
            }
            if (response.metadata() != null && response.metadata().modelName() != null) {
                modelName = response.metadata().modelName();
            }

            saveLog(roleType, promptVersion, traceId, provider, modelName,
                    systemPrompt + "\n\n" + userPrompt, text,
                    promptTokens, completionTokens, totalTokens, cost, "SUCCESS", null);
            return new ChatResult(text, promptTokens, completionTokens, totalTokens, modelName, cost);
        } catch (Exception e) {
            long cost = System.currentTimeMillis() - start;
            // 失败也要落表：这是"外部调用有日志"的验收点，不能只在成功时记录
            saveLog(roleType, promptVersion, traceId, provider, configuredModel,
                    systemPrompt + "\n\n" + userPrompt, null,
                    null, null, null, cost, "FAILED", e.getMessage());
            log.warn("LLM 调用失败 role={} version={} trace={}：{}", roleType, promptVersion, traceId, e.getMessage());
            // 转成非受检异常向上抛，由单仓库 try/catch 兜住，不影响其他仓库生成
            throw new LlmCallException(roleType + " 调用失败：" + e.getMessage(), e);
        }
    }

    /** 日志落库本身不能再抛异常把主流程带崩：包一层 try/catch */
    private void saveLog(String roleType, String promptVersion, String traceId, String provider,
                         String modelName, String input, String output,
                         Integer promptTokens, Integer completionTokens, Integer totalTokens,
                         long latencyMs, String status, String error) {
        try {
            RrLlmCallLog row = new RrLlmCallLog();
            row.setTraceId(traceId);
            row.setRoleType(roleType);
            row.setProvider(provider);
            row.setModelName(modelName);
            row.setPromptVersion(promptVersion);
            row.setInputText(clip(input));
            row.setOutputText(clip(output));
            row.setPromptTokens(promptTokens);
            row.setCompletionTokens(completionTokens);
            row.setTotalTokens(totalTokens);
            row.setLatencyMs(latencyMs);
            row.setCallStatus(status);
            row.setErrorMessage(error == null ? null : clip(error, ERROR_MAX));
            row.setCreateTime(LocalDateTime.now());
            callLogMapper.insertSelective(row);
        } catch (Exception logError) {
            log.error("LLM 调用日志落库失败 role={} trace={}：{}", roleType, traceId, logError.getMessage());
        }
    }

    /** 供应商标识：优先从 base-url 主机名识别，识别不出就用主机名本身 */
    private String provider() {
        String baseUrl = props.getLlm().getBaseUrl();
        if (baseUrl == null || baseUrl.isBlank()) {
            return "unknown";
        }
        String lower = baseUrl.toLowerCase();
        if (lower.contains("deepseek")) {
            return "deepseek";
        }
        if (lower.contains("openai")) {
            return "openai";
        }
        try {
            java.net.URI uri = java.net.URI.create(baseUrl);
            return uri.getHost() == null ? "custom" : uri.getHost();
        } catch (Exception e) {
            return "custom";
        }
    }

    private static String clip(String text) {
        return clip(text, TEXT_MAX);
    }

    private static String clip(String text, int max) {
        if (text == null) {
            return null;
        }
        return text.length() <= max ? text : text.substring(0, max);
    }

    /** LLM 调用失败的统一异常，service 用它区分"模型问题"和"业务问题" */
    public static class LlmCallException extends RuntimeException {
        public LlmCallException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}