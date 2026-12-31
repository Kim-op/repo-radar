package com.reporadar.modules.feed.service;

import com.reporadar.modules.feed.vo.DailyFeedVO;
import com.reporadar.modules.feed.vo.RepoFeedDetailVO;

import java.time.LocalDate;
import java.util.List;

/**
 * 推文流服务（M6）。
 * <p>
 * 只读：三个方法全是查询，不产生任何写入。
 * 发布、下架这类"改状态"的动作全部留在 M8 审核后台，M6 的接口可以安全地对外开放。
 */
public interface FeedService {

    /**
     * 有已发布内容的日期列表（倒序）。
     * <p>
     * 前端顶部的日期切换器用它渲染；没有返回空数组，前端显示"还没有任何一期"。
     */
    List<LocalDate> dates();

    /**
     * 某一期的推文内容。
     *
     * @param date 日期，null 表示"最新一期"（前端首次进入不传日期）
     */
    DailyFeedVO daily(LocalDate date);

    /**
     * 项目详情：仓库信息 + 当期评分 + 当期卡片 + 排障案例（含证据）。
     *
     * @param repoId 仓库 ID
     * @param date   刊期日期，null 表示"这个仓库最近一次出现在哪一期"
     */
    RepoFeedDetailVO repoDetail(Long repoId, LocalDate date);
}