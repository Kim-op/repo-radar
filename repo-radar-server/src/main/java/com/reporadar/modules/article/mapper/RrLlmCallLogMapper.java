package com.reporadar.modules.article.mapper;

import com.mybatisflex.core.BaseMapper;
import com.reporadar.modules.article.entity.RrLlmCallLog;
import org.apache.ibatis.annotations.Mapper;

/**
 * 大模型调用日志 Mapper。M4 只做 insert（append-only），不提供修改/删除。
 */
@Mapper
public interface RrLlmCallLogMapper extends BaseMapper<RrLlmCallLog> {
}