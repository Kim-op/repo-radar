package com.reporadar.modules.collect.mapper;

import com.mybatisflex.core.BaseMapper;
import com.reporadar.modules.collect.entity.RrRepo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;
import java.util.List;

/**
 * 仓库表 Mapper。
 * <p>
 * 继承 BaseMapper 就白拿了 insertSelective / update(entity, true) / selectOneById 这些基础方法，
 * 只有"按业务唯一键查"需要自己写，避免每次都用 QueryWrapper 拼条件。
 * <p>
 * 注意 MyBatis Flex 没有 updateSelectiveById 这个名字，只有 update(实体, 是否忽略 null)，
 * 第二个参数传 true 就是"只更新非 null 字段"。
 */
@Mapper
public interface RrRepoMapper extends BaseMapper<RrRepo> {

    /**
     * 按 GitHub 仓库 ID 查（业务唯一键）。
     * 手写 SQL 要自己带 deleted = 0，逻辑删除只在 BaseMapper 的自动方法里生效。
     */
    @Select("SELECT * FROM rr_repo WHERE github_repo_id = #{githubRepoId} AND deleted = 0 LIMIT 1")
    RrRepo selectByGithubRepoId(@Param("githubRepoId") Long githubRepoId);

    /**
     * 查某一天的所有候选仓库（M2 清洗的数据来源）。
     * <p>
     * 为什么用 JOIN 而不是"先查候选、再按 id 批量查仓库"：
     * 一次 SQL 拿到全部字段，50 条数据也是毫秒级；拆两步要多一次往返，
     * 而且第二步还要处理 IN 列表长度（以后候选变多就得考虑分批）。
     * <p>
     * 手写 SQL 必须自己带 r.deleted = 0——逻辑删除只在 BaseMapper 的自动方法里生效。
     */
    @Select("""
            SELECT r.*
            FROM rr_repo_candidate c
            JOIN rr_repo r ON r.id = c.repo_id
            WHERE c.candidate_date = #{candidateDate}
              AND r.deleted = 0
            ORDER BY c.source_type, c.source_rank
            """)
    List<RrRepo> selectByCandidateDate(@Param("candidateDate") LocalDate candidateDate);
}