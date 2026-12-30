package com.reporadar.modules.collect.mapper;

import com.mybatisflex.core.BaseMapper;
import com.reporadar.modules.collect.entity.RrRepoDailySnapshot;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;
import java.util.List;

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

    /**
     * 一次取某一天的全部快照（M3 评分用）。
     * <p>
     * 为什么不用上面的方法在循环里逐条查：47 条就是 47 次数据库往返，
     * 本地感觉不出来，一旦库在远端或加了网络延迟，这一块就是最慢的地方。
     * 一次捞回当天所有快照（50 行左右）再在内存里按 repo_id 建索引，是典型的"用内存换往返"。
     * 表上有 (repo_id, snapshot_date) 唯一键，按 snapshot_date 单列查虽然用不上这个索引，
     * 但一天只有 50 行，全表扫也就一页数据，不值得为它再加一个索引。
     */
    @Select("SELECT * FROM rr_repo_daily_snapshot WHERE snapshot_date = #{date}")
    List<RrRepoDailySnapshot> selectByDate(@Param("date") LocalDate date);
}