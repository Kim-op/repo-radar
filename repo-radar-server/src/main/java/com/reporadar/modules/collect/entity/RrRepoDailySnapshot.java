package com.reporadar.modules.collect.entity;

import com.mybatisflex.annotation.Column;
import com.mybatisflex.annotation.Id;
import com.mybatisflex.annotation.KeyType;
import com.mybatisflex.annotation.Table;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 仓库每日快照（rr_repo_daily_snapshot）。
 * <p>
 * 必须每天存一条，不能只更新 rr_repo 的当前 Star 数：
 * 热度分要靠"7 天涨了多少"，只留当前值就永远算不出来，也无法复盘历史。
 * 唯一键 (repo_id, snapshot_date) 保证同一天重复跑不会写两条。
 */
@Data
@Table("rr_repo_daily_snapshot")
public class RrRepoDailySnapshot {

    @Id(keyType = KeyType.Auto)
    private Long id;

    private Long repoId;

    private LocalDate snapshotDate;

    private Integer starCount;

    private Integer forkCount;

    private Integer openIssueCount;

    /** 近 1 天新增 Star，没有前一天快照时留 null（DB 默认 0） */
    @Column("star_increment_1d")
    private Integer starIncrement1d;

    @Column("star_increment_7d")
    private Integer starIncrement7d;

    @Column("fork_increment_7d")
    private Integer forkIncrement7d;

    /** 以下四个需要额外调 GitHub 接口，M1 先留空，等详情拉取阶段再补 */
    private Integer contributorCount;

    @Column("release_count_90d")
    private Integer releaseCount90d;

    @Column("commit_count_30d")
    private Integer commitCount30d;

    @Column("pr_merged_count_30d")
    private Integer prMergedCount30d;

    @Column("issue_closed_count_30d")
    private Integer issueClosedCount30d;

    private LocalDateTime pushedAt;

    /** GitHub 原始返回，JSON 列 */
    private String rawPayload;

    private LocalDateTime createTime;
}