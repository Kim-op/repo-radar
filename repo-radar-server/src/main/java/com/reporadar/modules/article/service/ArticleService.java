package com.reporadar.modules.article.service;

import com.reporadar.modules.article.vo.ArticleVO;
import com.reporadar.modules.article.vo.GenerateResultVO;

import java.time.LocalDate;
import java.util.List;

/**
 * 项目卡生成服务（M4）。
 */
public interface ArticleService {

    /**
     * 对当天入选仓库跑 Writer→Critic 两段式生成。
     *
     * @param date   评分日期（同时也是刊期日期），null 取今天
     * @param force  true=已存在的卡片也重新生成；false=已存在的直接跳过（幂等省钱）
     * @param repoId 非空时只生成这一个仓库（灰度验证 / 单卡重跑用）；null 跑全部入选仓库
     */
    GenerateResultVO generate(LocalDate date, boolean force, Long repoId);

    /** 查某天刊期下的全部项目卡（含亮点数组解析），按展示顺序 */
    List<ArticleVO> listByDate(LocalDate date);

    /** 卡片详情：额外带该仓库的 M5 案例作为证据来源 */
    ArticleVO detail(Long articleId);
}