package com.reporadar.modules.clean.entity;

import com.mybatisflex.annotation.Id;
import com.mybatisflex.annotation.KeyType;
import com.mybatisflex.annotation.Table;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 仓库每日清洗结果（rr_repo_clean_result）。
 * <p>
 * 为什么单独一张表、而不是往 rr_repo_candidate 上加两列：
 * 候选表存的是"采集事实"（谁在什么时候被哪个渠道发现），这张表存的是"分析结论"
 * （按哪版规则、为什么留下或丢掉）。事实删了就没法复盘，结论可以按新规则重算，
 * 两者生命周期不一样，混在一张表里以后改规则要动事实表，风险高。
 * <p>
 * 字段全是普通类型，没有带数字的列名，所以不需要写 @Column——
 * 这一点和 rr_repo_daily_snapshot 不同（那边 starIncrement1d 必须手写 @Column，
 * 因为 MyBatis Flex 驼峰转下划线遇到数字不会补下划线）。
 */
@Data
@Table("rr_repo_clean_result")
public class RrRepoCleanResult {

    @Id(keyType = KeyType.Auto)
    private Long id;

    /** 对应 rr_repo.id */
    private Long repoId;

    /** 清洗日期，与候选的 candidate_date 对齐，这样按天查两边数据能对上 */
    private LocalDate cleanDate;

    /**
     * 是否通过：1 通过 / 0 拒绝。
     * 用 Integer 而不是 Boolean，是为了和项目里其他表（is_fork、is_archived）保持一致，
     * 同一个库里别出现"同一含义两种写法"，查库时容易写错条件。
     */
    private Integer passed;

    /** 拒绝原因枚举名，如 STALE；通过时为 null */
    private String rejectReason;

    /** 拒绝明细：命中哪条规则、实际值多少、阈值多少，事后复盘只看这一列就够 */
    private String rejectDetail;

    /** 规则版本，如 CLEAN_V1。改规则必须改版本号，否则历史结论失去意义 */
    private String ruleVersion;

    private LocalDateTime createTime;
}