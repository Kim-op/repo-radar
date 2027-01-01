package com.reporadar.modules.feedback.mapper;

import lombok.Data;
import org.apache.ibatis.annotations.*;

import java.time.LocalDate;
import java.util.List;

/**
 * 反馈 Mapper（M7）。
 * <p>
 * 五条读、两条写（插 / 删），没有 UPDATE：
 * 反馈是"有或没有"的二值状态，切换靠删了再插，不需要改行。
 */
@Mapper
public interface FeedbackMapper {

    /** 某用户在某仓库上已有的全部反馈类型（前端渲染按钮选中态用） */
    @Select("""
            SELECT feedback_type
            FROM rr_user_feedback
            WHERE user_id = #{userId} AND repo_id = #{repoId}
            """)
    List<String> selectTypes(@Param("userId") String userId, @Param("repoId") Long repoId);

    /** 判断某一条反馈是否存在（切换用） */
    @Select("""
            SELECT COUNT(*)
            FROM rr_user_feedback
            WHERE user_id = #{userId} AND repo_id = #{repoId} AND feedback_type = #{feedbackType}
            """)
    int countOne(@Param("userId") String userId,
                 @Param("repoId") Long repoId,
                 @Param("feedbackType") String feedbackType);

    /**
     * 插入一条反馈。
     * <p>
     * 不用 INSERT IGNORE：撞唯一键应该抛异常让上层知道"逻辑算错了"，
     * 静默忽略会掩盖"没查就插"的 bug。要幂等就在上层先 countOne。
     */
    @Insert("""
            INSERT INTO rr_user_feedback (user_id, article_id, repo_id, feedback_type, feedback_date)
            VALUES (#{userId}, #{articleId}, #{repoId}, #{feedbackType}, #{feedbackDate})
            """)
    int insertFeedback(@Param("userId") String userId,
                       @Param("articleId") Long articleId,
                       @Param("repoId") Long repoId,
                       @Param("feedbackType") String feedbackType,
                       @Param("feedbackDate") LocalDate feedbackDate);

    @Delete("""
            DELETE FROM rr_user_feedback
            WHERE user_id = #{userId} AND repo_id = #{repoId} AND feedback_type = #{feedbackType}
            """)
    int deleteFeedback(@Param("userId") String userId,
                       @Param("repoId") Long repoId,
                       @Param("feedbackType") String feedbackType);

    /**
     * 自动判定写入"读过"，is_auto=1。
     * <p>
     * 这条是全模块唯一用 INSERT IGNORE 的地方，并且是**故意的**：自动判定会被反复触发
     * （同一仓库打开两次、滚到底两次），撞 uk_user_feedback 是正常情况而不是逻辑错误，
     * 让它静默跳过比"先查再插"少一次往返。手动那条 {@link #insertFeedback} 仍然不 IGNORE，
     * 那里撞键就是真算错了。
     */
    @Insert("""
            INSERT IGNORE INTO rr_user_feedback
                (user_id, article_id, repo_id, feedback_type, feedback_date, is_auto)
            VALUES (#{userId}, #{articleId}, #{repoId}, 'READ', #{feedbackDate}, 1)
            """)
    int insertAutoRead(@Param("userId") String userId,
                       @Param("articleId") Long articleId,
                       @Param("repoId") Long repoId,
                       @Param("feedbackDate") LocalDate feedbackDate);

    /** 这条「读过」是不是系统自动记的（没有记录返回 null） */
    @Select("""
            SELECT is_auto FROM rr_user_feedback
            WHERE user_id = #{userId} AND repo_id = #{repoId} AND feedback_type = 'READ'
            """)
    Integer selectReadAuto(@Param("userId") String userId, @Param("repoId") Long repoId);

    /**
     * 用户是否明确取消过「读过」。
     * <p>
     * 这张表是"否定也要留痕"：只靠删 rr_user_feedback 的 READ 行是不行的，
     * 删完下次再打开详情页，自动判定又会把它写回来，用户会觉得自己按了个假按钮。
     */
    @Select("""
            SELECT COUNT(*) FROM rr_user_read_optout
            WHERE user_id = #{userId} AND repo_id = #{repoId}
            """)
    int countReadOptOut(@Param("userId") String userId, @Param("repoId") Long repoId);

    @Insert("""
            INSERT IGNORE INTO rr_user_read_optout (user_id, repo_id)
            VALUES (#{userId}, #{repoId})
            """)
    int insertReadOptOut(@Param("userId") String userId, @Param("repoId") Long repoId);

    @Delete("""
            DELETE FROM rr_user_read_optout
            WHERE user_id = #{userId} AND repo_id = #{repoId}
            """)
    int deleteReadOptOut(@Param("userId") String userId, @Param("repoId") Long repoId);

    /**
     * 某天的**手点**反馈按类型计数（后台概览用）。
     * <p>
     * 必须排除 is_auto：自动判定一天能写几十条，混进"今日反馈"会让这个数字
     * 变成"今天点开过多少项目"，看着像 bug。自动那批单独用 {@link #countAutoRead} 报。
     */
    @Select("""
            SELECT feedback_type, COUNT(*) AS cnt
            FROM rr_user_feedback
            WHERE feedback_date = #{date} AND is_auto = 0
            GROUP BY feedback_type
            """)
    List<TypeCount> countByType(@Param("date") LocalDate date);

    /** 某天系统自动记下的「读过」条数（和手点分开展示） */
    @Select("""
            SELECT COUNT(*) FROM rr_user_feedback
            WHERE feedback_date = #{date} AND feedback_type = 'READ' AND is_auto = 1
            """)
    int countAutoRead(@Param("date") LocalDate date);

    /**
     * 某天被标记"不感兴趣"最多的仓库。
     * <p>
     * 单人本地版这个榜单最多 1 条，但它决定了 M7 怎么闭环：
     * 这些仓库在下一轮选品里应该被降权或直接排除。
     */
    @Select("""
            SELECT f.repo_id, r.full_name AS repo_full_name, COUNT(*) AS cnt
            FROM rr_user_feedback f
            JOIN rr_repo r ON r.id = f.repo_id
            WHERE f.feedback_type = 'NOT_INTERESTED' AND f.feedback_date = #{date}
            GROUP BY f.repo_id, r.full_name
            ORDER BY cnt DESC, f.repo_id ASC
            LIMIT #{limit}
            """)
    List<RepoCount> notInterestedTop(@Param("date") LocalDate date, @Param("limit") int limit);

    /**
     * 某个用户标记过"不感兴趣"的全部仓库（跨日期）。
     * <p>
     * 这是闭环真正的"出口"：M3 下一轮评分 / M4 下一轮生成时拿这份名单做排除，
     * 用户说不想看的项目就不会再出现。接口单独暴露，M7 自己不消费。
     */
    @Select("""
            SELECT DISTINCT f.repo_id, r.full_name AS repo_full_name
            FROM rr_user_feedback f
            JOIN rr_repo r ON r.id = f.repo_id
            WHERE f.user_id = #{userId} AND f.feedback_type = 'NOT_INTERESTED'
            ORDER BY f.repo_id
            """)
    List<RepoCount> selectExclusions(@Param("userId") String userId);

    /** 类型计数投影 */
    @Data
    class TypeCount {
        private String feedbackType;
        private Integer cnt;
    }

    /** 仓库计数投影：仓库 + 次数（exclusions 里次数恒为 null） */
    @Data
    class RepoCount {
        private Long repoId;
        private String repoFullName;
        private Integer cnt;
    }
}