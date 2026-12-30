package com.reporadar.modules.issuecase.mapper;

import com.mybatisflex.core.BaseMapper;
import com.reporadar.modules.issuecase.entity.RrCommit;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 提交表 Mapper。
 */
@Mapper
public interface RrCommitMapper extends BaseMapper<RrCommit> {

    /** UK 是 (repo_id, commit_sha)，同一仓库同一提交只有一条 */
    @Select("""
            SELECT * FROM rr_commit
            WHERE repo_id = #{repoId} AND commit_sha = #{sha}
            LIMIT 1
            """)
    RrCommit selectByRepoSha(@Param("repoId") Long repoId, @Param("sha") String sha);
}