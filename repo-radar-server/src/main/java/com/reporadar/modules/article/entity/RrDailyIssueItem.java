package com.reporadar.modules.article.entity;

import com.mybatisflex.annotation.Id;
import com.mybatisflex.annotation.KeyType;
import com.mybatisflex.annotation.Table;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 刊期项目（rr_daily_issue_item）：一期里的一个仓库，带展示顺序和评分 ID。
 * <p>
 * uk_daily_repo 保证同一期同一仓库只有一行，M4 重跑是幂等 upsert；
 * score_id 把"这张卡基于哪次评分"钉死，是"绑定数据快照"的关键一环
 * （评分明细在 rr_repo_score.score_detail，M5 案例在 rr_issue_case，都能沿 repo_id + 日期追溯）。
 */
@Data
@Table("rr_daily_issue_item")
public class RrDailyIssueItem {

    @Id(keyType = KeyType.Auto)
    private Long id;

    private Long dailyIssueId;

    private Long repoId;

    /** 当天入选评分行 ID（rr_repo_score.id） */
    private Long scoreId;

    /** 展示顺序：按总分倒序，第 1 名是 1 */
    private Integer itemOrder;

    private LocalDateTime createTime;
}