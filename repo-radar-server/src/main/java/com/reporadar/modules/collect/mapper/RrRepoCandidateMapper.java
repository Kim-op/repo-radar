package com.reporadar.modules.collect.mapper;

import com.mybatisflex.core.BaseMapper;
import com.reporadar.modules.collect.entity.RrRepoCandidate;
import com.reporadar.modules.collect.vo.CandidateVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;
import java.util.List;

/**
 * 候选表 Mapper。
 */
@Mapper
public interface RrRepoCandidateMapper extends BaseMapper<RrRepoCandidate> {

    /** 判断当天这个仓库是否已经入过候选池，实现幂等 */
    @Select("SELECT * FROM rr_repo_candidate WHERE repo_id = #{repoId} AND candidate_date = #{date} LIMIT 1")
    RrRepoCandidate selectByRepoAndDate(@Param("repoId") Long repoId, @Param("date") LocalDate date);

    /**
     * 查某天的候选列表，带上仓库展示字段。
     * <p>
     * 候选表本身只存 repo_id，前端要看到项目名和 Star 就必须 join。
     * 这里用显式别名，不完全依赖 map-underscore-to-camel-case，改字段名时更容易发现。
     * <p>
     * 排序先按 source_keyword 再按 source_rank：source_rank 是"渠道内名次"，
     * 两个渠道各自从 1 开始数，只按 rank 排会让两个渠道的记录交错在一起。
     */
    @Select("""
            SELECT c.id                   AS id,
                   c.repo_id              AS repoId,
                   c.candidate_date       AS candidateDate,
                   c.source_type          AS sourceType,
                   c.source_rank          AS sourceRank,
                   c.source_keyword       AS sourceKeyword,
                   r.full_name            AS fullName,
                   r.html_url             AS htmlUrl,
                   r.language             AS language,
                   r.description          AS description,
                   r.star_count           AS starCount,
                   r.fork_count           AS forkCount
            FROM rr_repo_candidate c
            JOIN rr_repo r ON r.id = c.repo_id
            WHERE c.candidate_date = #{date}
              AND r.deleted = 0
            ORDER BY c.source_keyword ASC, c.source_rank ASC
            """)
    List<CandidateVO> selectCandidateViewByDate(@Param("date") LocalDate date);
}