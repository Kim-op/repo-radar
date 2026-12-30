package com.reporadar.modules.issuecase.mapper;

import com.mybatisflex.core.BaseMapper;
import com.reporadar.modules.issuecase.entity.RrIssue;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * Issue 表 Mapper。
 * <p>
 * 沿用项目铁律：一张表一个 Mapper，类名全局唯一（MyBatis 的 bean 名只看简单类名）。
 */
@Mapper
public interface RrIssueMapper extends BaseMapper<RrIssue> {

    /** 按 GitHub Issue ID 查，幂等 upsert 的第一步（跨仓库唯一，所以只用这一个条件） */
    @Select("SELECT * FROM rr_issue WHERE github_issue_id = #{githubIssueId} LIMIT 1")
    RrIssue selectByGithubId(@Param("githubIssueId") Long githubIssueId);

    /** 按仓库 + Issue 编号查：UK 是 (repo_id, issue_number)，所以最多一条 */
    @Select("""
            SELECT * FROM rr_issue
            WHERE repo_id = #{repoId} AND issue_number = #{issueNumber}
            LIMIT 1
            """)
    RrIssue selectByRepoAndNumber(@Param("repoId") Long repoId,
                                  @Param("issueNumber") Integer issueNumber);

    /**
     * 某仓库最近的 Issue（按 GitHub 侧更新时间倒序）。
     * 用于"成案时按仓库取候选"，不参与判定逻辑，只是喂数据。
     */
    @Select("""
            SELECT * FROM rr_issue
            WHERE repo_id = #{repoId}
            ORDER BY updated_at DESC
            LIMIT #{limit}
            """)
    List<RrIssue> selectRecentByRepo(@Param("repoId") Long repoId,
                                     @Param("limit") int limit);
}