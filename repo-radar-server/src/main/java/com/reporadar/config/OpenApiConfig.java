package com.reporadar.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.servers.Server;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * Knife4j / OpenAPI 3 文档配置。
 * <p>
 * 访问地址：/doc.html（Knife4j 界面）、/v3/api-docs（原始 JSON）。
 * 分组 id 用英文（拼进 URL），displayName 用中文（界面展示）。
 * 新增模块时在下面追加一个分组即可，不用改各 Controller。
 * @author Cammy
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI repoRadarOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("RepoRadar 接口文档")
                        .version("v1")
                        .description("""
                                RepoRadar 开源项目雷达后端接口。
                                每日采集 GitHub 候选项目 → 打分筛选 → 排障分析 → 生成观察卡 → 推文流展示。

                                约定：
                                - 统一返回结构 { code, message, data }，code=0 表示成功
                                - 对 GitHub 全程只读，不做任何写操作
                                - 模型只做归纳，所有结论必须可追溯到原始证据
                                """)
                        .contact(new Contact().name("RepoRadar").url("https://github.com/Kim-op/repo-radar"))
                        .license(new License().name("MIT")))
                .servers(List.of(
                        new Server().url("http://127.0.0.1:8089").description("本地开发环境")
                ));
    }

    /** 系统类接口：健康检查等 */
    @Bean
    public GroupedOpenApi systemApi() {
        return build("01-system", "系统", "/api/health/**");
    }

    @Bean
    public GroupedOpenApi collectApi() {
        return build("02-collect", "采集 M1", "/api/collect/**");
    }

    /**
     * M2 清洗分组。
     * 分组 id 的序号按"流水线顺序"排：M1 采集 → M2 清洗 → M3 评分 → …
     * 所以这个组插在 02 和 04 之间，后面几个组的序号整体后移了一位。
     * 序号只是给人看的，真正决定匹配范围的是路径模式。
     */
    @Bean
    public GroupedOpenApi cleanApi() {
        return build("03-clean", "清洗 M2", "/api/clean/**");
    }

    @Bean
    public GroupedOpenApi scoreApi() {
        return build("04-score", "评分 M3", "/api/score/**");
    }

    @Bean
    public GroupedOpenApi issueCaseApi() {
        // 路径是 /api/issuecase（一个词），不是 /api/issue-case：
        // 模块包名叫 issuecase，接口前缀跟着包名走，避免"包叫 A、路径叫 B"两套写法
        return build("05-issue-case", "排障分析 M5", "/api/issuecase/**");
    }

    @Bean
    public GroupedOpenApi articleApi() {
        return build("06-article", "项目卡 M4", "/api/article/**");
    }

    @Bean
    public GroupedOpenApi feedApi() {
        return build("07-feed", "推文流 M6", "/api/feed/**");
    }

    @Bean
    public GroupedOpenApi adminApi() {
        return build("08-admin", "审核后台 M8", "/api/admin/**");
    }

    @Bean
    public GroupedOpenApi feedbackApi() {
        return build("09-feedback", "反馈 M7", "/api/feedback/**");
    }

    @Bean
    public GroupedOpenApi pipelineApi() {
        // 10 号分组：它不属于任何单个 M 模块，是"把 M1→M8 串成一条链"的编排层
        return build("10-pipeline", "一键出刊", "/api/pipeline/**");
    }

    @Bean
    public GroupedOpenApi shelfApi() {
        // 11 号分组：读者侧视图，数据来自 M7 的标记，不产生新内容
        return build("11-shelf", "我的书架", "/api/shelf/**");
    }

    private GroupedOpenApi build(String group, String displayName, String pathPattern) {
        return GroupedOpenApi.builder()
                .group(group)
                .displayName(displayName)
                .pathsToMatch(pathPattern)
                .build();
    }
}
