package com.reporadar.modules.article.entity;

import com.mybatisflex.annotation.Id;
import com.mybatisflex.annotation.KeyType;
import com.mybatisflex.annotation.Table;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 每日刊期（rr_daily_issue）。
 * <p>
 * 表本身是 M6 推文展示的主表，但 rr_repo_article.daily_issue_item_id 是 NOT NULL，
 * 而 M4 在开发顺序上先于 M6——所以 M4 只做"最小刊期骨架"：
 * 生成前确保当天有一条 DRAFT 刊期，M6 再补标题、发布状态和前端展示。
 * 这样文章表的外键语义在 M4 就成立，不用为了绕开 NOT NULL 去改表结构。
 */
@Data
@Table("rr_daily_issue")
public class RrDailyIssue {

    @Id(keyType = KeyType.Auto)
    private Long id;

    private LocalDate issueDate;

    private String title;

    private String subtitle;

    /** DRAFT / REVIEWING / PUBLISHED / OFFLINE。M4 创建时固定 DRAFT，不发布 */
    private String publishStatus;

    private LocalDateTime publishedAt;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}