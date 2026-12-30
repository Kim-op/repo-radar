package com.reporadar.modules.issuecase.mapper;

import com.mybatisflex.core.BaseMapper;
import com.reporadar.modules.issuecase.entity.RrPullRequest;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * PR 表 Mapper。
 */
@Mapper
public interface RrPullRequestMapper extends BaseMapper<RrPullRequest> {

    @Select("SELECT * FROM rr_pull_request WHERE github_pr_id = #{githubPrId} LIMIT 1")
    RrPullRequest selectByGithubId(@Param("githubPrId") Long githubPrId);

    @Select("""
            SELECT * FROM rr_pull_request
            WHERE repo_id = #{repoId} AND pr_number = #{prNumber}
            LIMIT 1
            """)
    RrPullRequest selectByRepoAndNumber(@Param("repoId") Long repoId,
                                        @Param("prNumber") Integer prNumber);

    /** 某仓库已合并的 PR，按合并时间倒序：找"哪次提交把问题修了"时先看这些 */
    @Select("""
            SELECT * FROM rr_pull_request
            WHERE repo_id = #{repoId} AND merged = 1
            ORDER BY merged_at DESC
            LIMIT #{limit}
            """)
    List<RrPullRequest> selectMergedByRepo(@Param("repoId") Long repoId,
                                           @Param("limit") int limit);
}