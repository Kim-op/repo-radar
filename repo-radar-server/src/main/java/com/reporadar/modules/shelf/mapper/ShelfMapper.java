package com.reporadar.modules.shelf.mapper;

import lombok.Data;
import org.apache.ibatis.annotations.*;

import java.time.LocalDate;
import java.util.List;

/**
 * 书架 Mapper。
 * <p>
 * 不新建"书架条目"表：书架的条目就是 M7 的反馈行（用户标了什么，书架上就有什么），
 * 唯一额外的状态是"置顶"，那件事单独存 rr_shelf_pin（见 sql/V4）。
 * 好处是**同一份标记只有一处真相**：详情页点"收藏"和书架里看到"收藏"，永远一致。
 */
@Mapper
public interface ShelfMapper {

    /**
     * 一次查全某用户的全部标记（含仓库信息、卡片标题、置顶标记）。
     * <p>
     * 排序一次定死：置顶 → 标记日期倒序 → id 倒序。前端拿到就渲染，
     * 不在 JS 里再排一遍——排序规则放两处，早晚会不一致。
     */
    @Select("""
            SELECT f.repo_id            AS repo_id,
                   r.full_name          AS repo_full_name,
                   r.description        AS description,
                   r.language           AS language,
                   r.star_count         AS star_count,
                   f.feedback_type      AS feedback_type,
                   f.feedback_date      AS feedback_date,
                   f.is_auto            AS auto_marked,
                   a.id                 AS article_id,
                   a.title              AS article_title,
                   (p.repo_id IS NOT NULL) AS pinned
            FROM rr_user_feedback f
            JOIN rr_repo r ON r.id = f.repo_id
            LEFT JOIN rr_repo_article a ON a.id = f.article_id
            LEFT JOIN rr_shelf_pin p ON p.user_id = f.user_id AND p.repo_id = f.repo_id
            WHERE f.user_id = #{userId}
            ORDER BY pinned DESC, f.feedback_date DESC, f.id DESC
            """)
    List<ShelfRow> selectShelf(@Param("userId") String userId);

    @Insert("""
            INSERT INTO rr_shelf_pin (user_id, repo_id)
            VALUES (#{userId}, #{repoId})
            """)
    int insertPin(@Param("userId") String userId, @Param("repoId") Long repoId);

    @Delete("""
            DELETE FROM rr_shelf_pin WHERE user_id = #{userId} AND repo_id = #{repoId}
            """)
    int deletePin(@Param("userId") String userId, @Param("repoId") Long repoId);

    @Select("""
            SELECT COUNT(*) FROM rr_shelf_pin WHERE user_id = #{userId} AND repo_id = #{repoId}
            """)
    int countPin(@Param("userId") String userId, @Param("repoId") Long repoId);

    /**
     * 取消某一类标记。
     * <p>
     * 这里只删"这一种类型"，不删这个仓库的所有标记：用户取消"稍后读"，
     * 不等于想把"收藏"也一起删掉。
     */
    @Delete("""
            DELETE FROM rr_user_feedback
            WHERE user_id = #{userId} AND repo_id = #{repoId} AND feedback_type = #{feedbackType}
            """)
    int deleteFeedback(@Param("userId") String userId,
                       @Param("repoId") Long repoId,
                       @Param("feedbackType") String feedbackType);

    /** 书架行投影 */
    @Data
    class ShelfRow {
        private Long repoId;
        private String repoFullName;
        private String description;
        private String language;
        private Integer starCount;
        private String feedbackType;
        private LocalDate feedbackDate;
        /** 1=系统自动判定写入（停留/滚到底），书架用它决定要不要挂「自动」小字 */
        private Boolean autoMarked;
        private Long articleId;
        private String articleTitle;
        private Boolean pinned;
    }
}
