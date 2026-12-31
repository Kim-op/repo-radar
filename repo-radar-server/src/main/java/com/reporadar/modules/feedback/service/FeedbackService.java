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

    /** 某仓库当前的反馈状态 */
    FeedbackStateVO state(Long repoId);

    /** 某天的反馈概览（后台用） */
    FeedbackSummaryVO summary(LocalDate date);

    /** 跨日期的"不感兴趣"排除名单（闭环出口，上游消费） */
    FeedbackSummaryVO exclusions();
}