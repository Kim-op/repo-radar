package com.reporadar.modules.collect.mapper;

import com.mybatisflex.core.BaseMapper;
import com.reporadar.modules.collect.entity.RrRepoDailySnapshot;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;

/**
 * 每日快照 Mapper。
 */
@Mapper
public interface RrRepoDailySnapshotMapper extends BaseMapper<RrRepoDailySnapshot> {

    /**
     * 按仓库 + 日期取快照。
     * 算 1 日 / 7 日增量时要拿历史快照对比，所以这个方法会被调用两次。
     */
    @Select("SELECT * FROM rr_repo_daily_snapshot WHERE repo_id = #{repoId} AND snapshot_date = #{date} LIMIT 1")
    RrRepoDailySnapshot selectByRepoAndDate(@Param("repoId") Long repoId, @Param("date") LocalDate date);
}