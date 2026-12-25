package com.reporadar.modules.collect.mapper;

import com.mybatisflex.core.BaseMapper;
import com.reporadar.modules.collect.entity.RrGenerationTask;
import org.apache.ibatis.annotations.Mapper;

/**
 * 任务表 Mapper。
 * 只有基础增改，不需要自定义 SQL。
 */
@Mapper
public interface RrGenerationTaskMapper extends BaseMapper<RrGenerationTask> {
}