package com.reporadar.modules.article.dto;

import lombok.Data;

import java.util.List;

/**
 * Writer（写作模型）一次产出的结构化项目卡。
 * <p>
 * 为什么要求模型输出 JSON 而不是 Markdown：
 * 项目卡要落进 rr_repo_article 的固定列（标题、一句话、亮点数组、学习等级……），
 * 还要被 Critic 逐字段核对；自由文本没法稳定落库，也没法做"哪个字段被打回"。
 * 字段名和表列对应（驼峰），解析后由 service 映射成实体。
 * <p>
 * 这个类只描述"模型应该返回什么"，不承担落库；模型少返回的字段允许为 null，
 * 由 service 决定是补默认值还是判失败，绝不在 DTO 里编内容。
 */
@Data
public class WriterArticle {

    /** 观点式标题：一句话说清"这个项目值得看什么"，禁止"xxx 项目介绍"这种废话标题 */
    private String title;

    /** 一句话定位 */
    private String oneLineIntro;

    /** 它解决什么问题（只能基于证据包里的事实） */
    private String problemSolved;

    /** 核心亮点，2~4 条，每条一句话 */
    private List<String> highlights;

    /**
     * 速读三条（WRITER_V2 起要求）：每条不超过 22 字，依次回答
     * "它做什么" / "最值得看的一处" / "上手门槛或已知坑"。
     * 允许为空：老 Prompt 或模型漏给时，service 落库为 null，前端不渲染。
     */
    private List<String> quickRead;

    /** QUICK_READ / CAREFUL_READ / SOURCE_READ */
    private String learningLevel;

    /** JUNIOR / MIDDLE / SENIOR */
    private String suitableLevel;

    /** 预计学习时间，如 "2~3 小时" */
    private String estimatedTime;

    /** 前置知识 */
    private String prerequisites;

    /** 冷静提醒：成熟度/风险/不适合人群 */
    private String cautionText;
}