package com.reporadar.modules.collect.enums;

/**
 * 候选来源类型。
 * <p>
 * 用枚举而不是裸字符串，是为了写库时不会拼错，将来加渠道（Hacker News）也能一眼看全。
 * 数据库里存的是 name()，与表注释里的 TRENDING/SEARCH/MANUAL 对应。
 */
public enum CandidateSourceType {

    /** GitHub Trending 榜单（官方没有 API，第一版暂不实现） */
    TRENDING,

    /** 搜索接口（本模块当前只用这一种） */
    SEARCH,

    /** 人工手动加入 */
    MANUAL
}