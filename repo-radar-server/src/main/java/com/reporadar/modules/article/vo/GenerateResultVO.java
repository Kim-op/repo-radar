package com.reporadar.modules.article.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * 项目卡生成结果（POST /api/article/generate 的返回）。
 * <p>
 * 和 M5 的 FetchResultVO 一样，验收数据直接从接口拿：
 * 每个仓库是 APPROVED / REJECTED / SKIPPED / FAILED 中的哪种、烧了多少 token、
 * 重写了几轮、失败原因是什么，都在 items 里。
 */
@Data
@Schema(description = "项目卡生成结果")
public class GenerateResultVO {

    private LocalDate date;
    private Long dailyIssueId;

    private int itemCount;
    private int articleCount;
    private int approvedCount;
    private int rejectedCount;
    private int skippedCount;
    private int failedCount;

    private int totalPromptTokens;
    private int totalCompletionTokens;
    private int totalTokens;
    private long costMs;

    private String writerPromptVersion;
    private String criticPromptVersion;
    private String writerModel;
    private String criticModel;

    private List<ItemResult> items = new ArrayList<>();

    @Data
    @Schema(description = "单个仓库的生成结果")
    public static class ItemResult {
        private Long repoId;
        private String repoFullName;
        private Integer itemOrder;

        /** APPROVED / REJECTED / SKIPPED / FAILED */
        private String status;
        private String title;
        private String reviewStatus;
        private String rejectReason;

        /** Writer+Critic（含打回重写）的调用次数 */
        private int callCount;
        private int totalTokens;
        private long costMs;
    }
}