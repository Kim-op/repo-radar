package com.reporadar.modules.collect.entity;

import com.mybatisflex.annotation.Column;
import com.mybatisflex.annotation.Id;
import com.mybatisflex.annotation.KeyType;
import com.mybatisflex.annotation.Table;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 仓库基础信息（rr_repo）。
 * <p>
 * 字段与表一一对应，MyBatis Flex 默认驼峰转下划线，所以不用逐个写 @Column(name)。
 * deleted 标记为逻辑删除字段后，BaseMapper 的查询会自动拼 deleted = 0。
 */
@Data
@Table("rr_repo")
public class RrRepo {

    @Id(keyType = KeyType.Auto)
    private Long id;

    /** GitHub 仓库 ID，业务唯一键 */
    private Long githubRepoId;

    /** owner/repo */
    private String fullName;

    private String ownerLogin;

    private String repoName;

    private String htmlUrl;

    private String description;

    private String homepage;

    private String language;

    private String licenseKey;

    private String defaultBranch;

    /** 0 否 1 是。用 Integer 而不是 Boolean，是为了和 MySQL TINYINT(1) 直接对应 */
    private Integer isFork;

    private Integer isArchived;

    private Integer isDisabled;

    private Integer starCount;

    private Integer forkCount;

    private Integer openIssueCount;

    private LocalDateTime pushedAt;

    private LocalDateTime githubCreatedAt;

    private LocalDateTime githubUpdatedAt;

    /** 首次进入候选池的时间，之后不再变 */
    private LocalDateTime firstSeenAt;

    /** 最近一次进入候选池的时间，每轮采集刷新 */
    private LocalDateTime lastSeenAt;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @Column(isLogicDelete = true)
    private Integer deleted;
}