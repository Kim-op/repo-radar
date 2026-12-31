package com.reporadar.modules.admin.mapper;

import com.reporadar.modules.article.entity.RrDailyIssue;
import com.reporadar.modules.article.entity.RrRepoArticle;
import lombok.Data;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 审核后台 Mapper（M8）。
 * <p>
 * 和 M6 的 FeedMapper 正好反过来：M6 是只读读者视角，这里是"运营视角"——
 * 要看得到草稿、要看得到每张卡的审核状态，还要能改状态。
 * 所以单独一套 SQL，不跟读者侧混。
 * <p>
 * 写操作只有三类：改刊期状态、改卡片审核状态、把卡片发布时间补上。
 * 全部是"按主键 UPDATE 单行"，没有批量删改，误操作半径小。
 */
@Mapper
public interface AdminMapper {

    /**
     * 刊期列表：按日期倒序，每个刊期带上三类卡片计数。
     * <p>
     * 三个 COUNT 用相关子查询而不是 JOIN + GROUP BY：
     * 刊期表一天一行，量级极小，子查询可读性远好于"一个 JOIN 出三种状态再条件聚合"。
     */
    @Select("""
            SELECT i.id,
                   i.issue_date,
                   i.title,
                   i.publish_status,
                   i.published_at,
                   (SELECT COUNT(*) FROM rr_daily_issue_item it
                     WHERE it.daily_issue_id = i.id) AS item_count,
                   (SELECT COUNT(*) FROM rr_daily_issue_item it
                      JOIN rr_repo_article a ON a.daily_issue_item_id = it.id
                     WHERE it.daily_issue_id = i.id AND a.review_status = 'APPROVED') AS approved_count,
                   (SELECT COUNT(*) FROM rr_daily_issue_item it
                      JOIN rr_repo_article a ON a.daily_issue_item_id = it.id
                     WHERE it.daily_issue_id = i.id AND a.review_status = 'PENDING') AS pending_count,
                   (SELECT COUNT(*) FROM rr_daily_issue_item it
                      JOIN rr_repo_article a ON a.daily_issue_item_id = it.id
                     WHERE it.daily_issue_id = i.id AND a.review_status = 'REJECTED') AS rejected_count
            FROM rr_daily_issue i
            ORDER BY i.issue_date DESC, i.id DESC
            LIMIT #{limit}
            """)
    List<IssueRow> selectIssues(@Param("limit") int limit);

    @Select("SELECT * FROM rr_daily_issue WHERE id = #{issueId} LIMIT 1")
    RrDailyIssue selectIssueById(@Param("issueId") Long issueId);

    /** 某刊期的全部项目（含卡片审核状态），按展示顺序 */
    @Select("""
            SELECT it.id          AS item_id,
                   it.item_order  AS item_order,
                   it.repo_id     AS repo_id,
                   r.full_name    AS repo_full_name,
                   a.id           AS article_id,
                   a.title        AS article_title,
                   a.learning_level AS learning_level,
                   a.review_status  AS review_status,
                   a.reject_reason  AS reject_reason
            FROM rr_daily_issue_item it
            JOIN rr_repo r ON r.id = it.repo_id
            LEFT JOIN rr_repo_article a ON a.daily_issue_item_id = it.id
            WHERE it.daily_issue_id = #{issueId}
            ORDER BY it.item_order ASC, it.id ASC
            """)
    List<ItemRow> selectIssueItems(@Param("issueId") Long issueId);

    @Select("SELECT * FROM rr_repo_article WHERE id = #{articleId} LIMIT 1")
    RrRepoArticle selectArticleById(@Param("articleId") Long articleId);

    /** 单条 item（重新生成卡片时需要它的日期 + 仓库 ID） */
    @Select("""
            SELECT it.id AS item_id,
                   it.daily_issue_id AS issue_id,
                   it.item_order AS item_order,
                   it.repo_id AS repo_id,
                   r.full_name AS repo_full_name,
                   i.issue_date AS issue_date
            FROM rr_daily_issue_item it
            JOIN rr_daily_issue i ON i.id = it.daily_issue_id
            JOIN rr_repo r ON r.id = it.repo_id
            WHERE it.id = #{itemId}
            LIMIT 1
            """)
    ItemRow selectItemById(@Param("itemId") Long itemId);

    /** 已通过审核的卡片数：发布的前置条件 */
    @Select("""
            SELECT COUNT(*)
            FROM rr_daily_issue_item it
            JOIN rr_repo_article a ON a.daily_issue_item_id = it.id
            WHERE it.daily_issue_id = #{issueId} AND a.review_status = 'APPROVED'
            """)
    int countApprovedArticles(@Param("issueId") Long issueId);

    /** 发布/下架：只改状态与发布时间两列，不碰业务字段 */
    @Update("""
            UPDATE rr_daily_issue
               SET publish_status = #{status},
                   published_at   = #{publishedAt}
             WHERE id = #{issueId}
            """)
    int updateIssuePublishStatus(@Param("issueId") Long issueId,
                                 @Param("status") String status,
                                 @Param("publishedAt") LocalDateTime publishedAt);

    /** 审核：通过时 reject_reason 置空，驳回时写原因 */
    @Update("""
            UPDATE rr_repo_article
               SET review_status = #{reviewStatus},
                   reject_reason = #{rejectReason}
             WHERE id = #{articleId}
            """)
    int updateArticleReview(@Param("articleId") Long articleId,
                            @Param("reviewStatus") String reviewStatus,
                            @Param("rejectReason") String rejectReason);

    /**
     * 把刊期项目在当期里的展示序号改回原值。
     * <p>
     * 为什么需要这一条：M4 的 generate(date, force, repoId) 在单仓库灰度模式下只遍历一个仓库，
     * 内部是"order 从 1 开始自增"，于是重生成第 2 位时会把它的 item_order 覆盖成 1，
     * 和真正的第 1 位撞号。M8 重生成完把序号还原，是本模块该负的责任，
     * 不去改 M4 已经验收过的生成逻辑。
     */
    @Update("""
            UPDATE rr_daily_issue_item
               SET item_order = #{itemOrder}
             WHERE id = #{itemId}
            """)
    int updateItemOrder(@Param("itemId") Long itemId, @Param("itemOrder") Integer itemOrder);

    /**
     * 刊期发布后，把该期所有已通过卡片的 published_at 补上。
     * <p>
     * 为什么不给 rr_repo_article 单独做"逐张发布"：一期是一个整体，
     * 刊期发布就意味着这 10 张卡对外可见，逐张写反而会留下"卡已发布但刊期还是草稿"的中间态。
     */
    @Update("""
            UPDATE rr_repo_article a
            JOIN rr_daily_issue_item it ON it.id = a.daily_issue_item_id
               SET a.published_at = #{publishedAt}
             WHERE it.daily_issue_id = #{issueId}
               AND a.review_status = 'APPROVED'
            """)
    int stampArticlePublishedAt(@Param("issueId") Long issueId,
                                @Param("publishedAt") LocalDateTime publishedAt);

    /** 刊期下架时，把卡片的 published_at 清空，和"未发布"保持一致 */
    @Update("""
            UPDATE rr_repo_article a
            JOIN rr_daily_issue_item it ON it.id = a.daily_issue_item_id
               SET a.published_at = NULL
             WHERE it.daily_issue_id = #{issueId}
            """)
    int clearArticlePublishedAt(@Param("issueId") Long issueId);

    /** 刊期行投影：刊期字段 + 三个计数 */
    @Data
    class IssueRow extends RrDailyIssue {
        private Integer itemCount;
        private Integer approvedCount;
        private Integer pendingCount;
        private Integer rejectedCount;
    }

    /** 项目行投影：item + 卡片摘要 */
    @Data
    class ItemRow {
        private Long itemId;
        private Long issueId;
        private Integer itemOrder;
        private Long repoId;
        private String repoFullName;
        private Long articleId;
        private String articleTitle;
        private String learningLevel;
        private String reviewStatus;
        private String rejectReason;
        private LocalDate issueDate;
    }
}