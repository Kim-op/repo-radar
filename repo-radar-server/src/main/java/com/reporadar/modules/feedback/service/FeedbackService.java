package com.reporadar.modules.feedback.service;

import com.reporadar.modules.feedback.vo.FeedbackStateVO;
import com.reporadar.modules.feedback.vo.FeedbackSummaryVO;

import java.time.LocalDate;

/**
 * 反馈服务（M7）。
 * <p>
 * 这一模块只负责"记录人的判断"，不负责"用判断去改内容"——
 * 排除名单由 /exclusions 暴露给上游（M3 评分 / M4 生成）去消费，
 * 反馈模块自己不偷偷改评分，边界清楚。
 */
public interface FeedbackService {

    /** 切换一个反馈：有就删、没有就加，返回切换后的完整状态 */
    FeedbackStateVO toggle(Long repoId, Long articleId, String feedbackType);

    /**
     * 自动判定记一条「读过」（停留够久 / 滚到底时由前端触发）。
     * <p>
     * 和 {@link #toggle} 分开是硬要求：toggle 是"有就删"，自动判定若复用它，
     * 同一个仓库打开两次会"加一条、再删一条"互相抵消。这个方法只做幂等新增。
     * 用户明确取消过的仓库（rr_user_read_optout）和自己手点过的，都不再写。
     */
    FeedbackStateVO autoRead(Long repoId, Long articleId);

    /** 某仓库当前的反馈状态 */
    FeedbackStateVO state(Long repoId);

    /** 某天的反馈概览（后台用） */
    FeedbackSummaryVO summary(LocalDate date);

    /** 跨日期的"不感兴趣"排除名单（闭环出口，上游消费） */
    FeedbackSummaryVO exclusions();
}