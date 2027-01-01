package com.reporadar.modules.article.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 项目卡列表/详情 VO。
 * <p>
 * highlights 在实体里是 JSON 字符串（方便原样落库），到 VO 这里解析成 List，
 * 前端不用自己 JSON.parse；枚举同时给原始值和中文标签的需求在 M4 暂时没有，
 * 前端按 learningLevel/suitableLevel 自己做映射即可（M6 会统一补标签）。
 */
@Data
@Schema(description = "项目观察卡")
public class ArticleVO {

    private Long id;
    private Long dailyIssueItemId;
    private Long repoId;

    private String repoFullName;
    private String repoLanguage;
    private Integer starCount;
    private LocalDate issueDate;

    private String title;
    private String oneLineIntro;
    private String problemSolved;
    private List<String> highlights;

    /** 速读三条（卡片直读用）；老卡为 null，前端整块不渲染 */
    @Schema(description = "速读三条：它做什么 / 最值得看的一处 / 上手门槛或已知坑")
    private List<String> quickRead;

    private String learningLevel;
    private String suitableLevel;
    private String estimatedTime;
    private String prerequisites;
    private String cautionText;

    private String writerPromptVersion;
    private String writerModelVersion;
    private String criticPromptVersion;
    private String criticModelVersion;

    /** PENDING / APPROVED / REJECTED（M4 不会出现 PUBLISHED） */
    private String reviewStatus;
    private String rejectReason;
    private LocalDateTime publishedAt;
    private LocalDateTime createTime;

    /** 详情接口才填：该仓库当天的 M5 排障案例（证据来源），列表接口为 null */
    private List<Object> cases;
}