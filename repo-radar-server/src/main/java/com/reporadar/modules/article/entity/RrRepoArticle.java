package com.reporadar.modules.article.entity;

import com.mybatisflex.annotation.Id;
import com.mybatisflex.annotation.KeyType;
import com.mybatisflex.annotation.Table;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 项目观察卡（rr_repo_article）——M4 的最终产物。
 * <p>
 * 一条记录绑定一个"刊期项目"（daily_issue_item_id，唯一键 uk_daily_item）：
 * 同一期同一个仓库只会有一张卡，重跑是 update 而不是新增。
 * <p>
 * 三个版本字段是"可复现"的关键：生成结果必须能回答"哪版 Prompt、哪个模型、
 * 基于哪一期数据"产出来的。review_status 只在 PENDING/APPROVED/REJECTED 之间流转，
 * M4 永远不会写 PUBLISHED——对外发布是 M8 审核 + M6 展示的事。
 */
@Data
@Table("rr_repo_article")
public class RrRepoArticle {

    @Id(keyType = KeyType.Auto)
    private Long id;

    /** 刊期项目 ID（rr_daily_issue_item.id），NOT NULL + 唯一：一张卡挂在一期的一个项目上 */
    private Long dailyIssueItemId;

    private Long repoId;

    /** 观点式标题：不是"xxx 简介"，而是一句有判断的话，由 Writer 生成 */
    private String title;

    /** 一句话定位：这个项目解决什么问题、适合谁 */
    private String oneLineIntro;

    /** 解决的问题（来自证据包，不许编功能） */
    private String problemSolved;

    /** 核心亮点，JSON 数组字符串，如 ["...","..."]；用 String 接，避免额外的类型处理器 */
    private String highlightsJson;

    /**
     * 速读三条，JSON 数组字符串（WRITER_V2 起产出）。
     * <p>
     * 和 highlights 的区别：highlights 是"亮点"，偏推荐语气；速读是"三句实质信息"（它做什么 /
     * 最值得看哪处 / 上手门槛或已知坑），专给首页卡片用，让读者不点开也能判断要不要读。
     * 老卡（WRITER_V1）这里是 null，前端整块不渲染，不做"补默认文案"以免编内容。
     */
    private String quickReadJson;

    /** QUICK_READ（速览）/ CAREFUL_READ（精读）/ SOURCE_READ（读源码） */
    private String learningLevel;

    /** JUNIOR / MIDDLE / SENIOR：适合什么基础的人 */
    private String suitableLevel;

    /** 预计学习时间，如 "2~3 小时" */
    private String estimatedTime;

    /** 前置知识，如 "Java 基础、Spring Boot 常用注解" */
    private String prerequisites;

    /** 冷静提醒：成熟度、风险、不适合什么人，避免一味吹捧 */
    private String cautionText;

    private String writerPromptVersion;

    private String writerModelVersion;

    private String criticPromptVersion;

    private String criticModelVersion;

    /** PENDING / APPROVED / REJECTED。M4 只产出这三个状态，绝不写 PUBLISHED */
    private String reviewStatus;

    /** Critic 打回原因（最终仍未通过时写入），通过时为 null */
    private String rejectReason;

    /** 发布时间：M4 阶段恒为 null，M8 审核发布时才写 */
    private LocalDateTime publishedAt;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}