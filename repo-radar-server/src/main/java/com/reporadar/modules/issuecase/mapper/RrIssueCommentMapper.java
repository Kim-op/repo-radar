package com.reporadar.modules.issuecase.mapper;

import com.mybatisflex.core.BaseMapper;
import com.reporadar.modules.issuecase.entity.RrIssueComment;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * Issue 评论表 Mapper。
 */
@Mapper
public interface RrIssueCommentMapper extends BaseMapper<RrIssueComment> {

    /** 按 GitHub 评论 ID 查（跨 Issue 全局唯一），upsert 第一步 */
    @Select("SELECT * FROM rr_issue_comment WHERE github_comment_id = #{githubCommentId} LIMIT 1")
    RrIssueComment selectByGithubId(@Param("githubCommentId") Long githubCommentId);

    /** 某条 Issue 的全部评论，按时间正序（看讨论要按发生顺序读） */
    @Select("""
            SELECT * FROM rr_issue_comment
            WHERE issue_id = #{issueId}
            ORDER BY created_at ASC
            """)
    List<RrIssueComment> selectByIssueId(@Param("issueId") Long issueId);

    /**
     * 清掉某条 Issue 的评论再重拉。
     * 为什么不只 upsert：评论会被编辑甚至删除，光靠 upsert 会把"已经删掉的旧评论"永远留在库里。
     * 一次请求就能拿全（单条 Issue 评论数有限），重拉覆盖最省心。
     */
    @Delete("DELETE FROM rr_issue_comment WHERE issue_id = #{issueId}")
    int deleteByIssueId(@Param("issueId") Long issueId);
}