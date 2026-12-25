package com.reporadar.modules.collect.entity;

import com.mybatisflex.annotation.Id;
import com.mybatisflex.annotation.KeyType;
import com.mybatisflex.annotation.Table;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 每日候选仓库（rr_repo_candidate）。
 * <p>
 * 一个仓库同一天只留一条，唯一键是 (repo_id, candidate_date)。
 * 保留 source_type / source_rank / source_keyword，是为了回答
 * "这个项目是从哪条渠道、哪次查询里捞出来的"，候选质量差时能回溯渠道。
 */
@Data
@Table("rr_repo_candidate")
public class RrRepoCandidate {

    @Id(keyType = KeyType.Auto)
    private Long id;

    private Long repoId;

    private LocalDate candidateDate;

    /** TRENDING / SEARCH / MANUAL */
    private String sourceType;

    /** 在来源列表里的原始名次，从 1 开始 */
    private Integer sourceRank;

    /** 具体查询语句，例如 created:>=2026-11-23 fork:false */
    private String sourceKeyword;

    /** 候选原始数据快照，出问题时不用再调一次接口 */
    private String rawPayload;

    private LocalDateTime createTime;
}