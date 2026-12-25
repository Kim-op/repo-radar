package com.reporadar.modules.collect.mapper;

import com.mybatisflex.core.BaseMapper;
import com.reporadar.modules.collect.entity.RrRepo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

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
}