package com.reporadar.modules.feedback.entity;

import com.mybatisflex.annotation.Id;
import com.mybatisflex.annotation.KeyType;
import com.mybatisflex.annotation.Table;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 用户反馈（rr_user_feedback）。
 * <p>
 * 表在 V1 就建好了，M7 第一次往里写。四个反馈类型是表注释里定死的：
 * READ（读过）/ FAVORITE（收藏）/ READ_LATER（稍后读）/ NOT_INTERESTED（不感兴趣）。
 * <p>
 * 唯一键是 (user_id, repo_id, feedback_type)——注意它不含 article_id：
 * 同一个仓库换了一天又是新卡片，但"我不感兴趣这个项目"的意图不该跟着刊期重复。
 * 所以反馈的粒度是"用户 × 仓库 × 类型"，article_id 只用来记录"当时看到的是哪张卡"。
 * <p>
 * 为什么 user_id 必须写具体值而不能留 NULL：MySQL 的唯一索引不约束 NULL，
 * 留 NULL 就能插出无数条重复行，UK 形同虚设。本地单人版统一用常量 local。
 */
@Data
@Table("rr_user_feedback")
public class RrUserFeedback {

    @Id(keyType = KeyType.Auto)
    private Long id;

    /** 用户标识，本地版固定 local */
    private String userId;

    /** 当时看到的那张卡，可以为 null（从榜单直接反馈时没有卡片） */
    private Long articleId;

    /** 仓库 ID，反馈的真正主体 */
    private Long repoId;

    /** READ / FAVORITE / READ_LATER / NOT_INTERESTED */
    private String feedbackType;

    /** 反馈日期，按天聚合时用它 */
    private LocalDate feedbackDate;

    private LocalDateTime createTime;
}