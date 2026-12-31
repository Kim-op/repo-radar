package com.reporadar.modules.score.vo;

import lombok.Data;

import java.time.LocalDate;

/**
 * 历史入选统计的一行（M3 附加表 rr_repo_select_stat + rr_repo 的展示字段）。
 * <p>
 * 为什么把仓库名、star、语言也带出来：
 * 前端这一块是"历史常客"列表，用户一眼要看到"哪个仓库、入过几次、多少 star"。
 * 如果只返回 repoId，前端还得再挨个查详情，N 次请求换一个字段，不划算。
 * 所以后端直接 JOIN 一次给全，代价是一条 SQL 而不是 N 条。
 */
@Data
public class SelectStatVO {

    /** 对应 rr_repo.id，前端跳详情页用 */
    private Long repoId;

    /** owner/repo 全名（字段名和 ScoreItemVO 的 fullName 保持一致，靠下划线转驼峰自动映射） */
    private String fullName;

    /** GitHub 仓库页地址，方便直接点走 */
    private String htmlUrl;

    /** 主语言，可能为空（有些仓库没标语言） */
    private String language;

    /** 当前 star 数 */
    private Integer starCount;

    /** 历史累计入选次数 */
    private Integer selectedCount;

    /** 第一次入选日期 */
    private LocalDate firstSelectedDate;

    /** 最近一次入选日期 */
    private LocalDate lastSelectedDate;
}
