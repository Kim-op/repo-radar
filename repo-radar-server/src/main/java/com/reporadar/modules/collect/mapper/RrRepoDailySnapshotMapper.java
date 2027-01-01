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
     * 取某仓库在指定日期之前（不含）最近的一条快照。
     * <p>
     * 7 日增量不能只认"正好 7 天前"那一天：本地手动跑、服务停过一天、或 GitHub 限流跳过，
     * 那天就是空的，增量直接归零 —— 热度分跟着塌，总分能掉 20 分。这里退回"最近的一条"，
     * 拿到实际跨度后按天折算，比直接算 0 诚实得多。
     */
    @Select("""
            SELECT * FROM rr_repo_daily_snapshot
            WHERE repo_id = #{repoId} AND snapshot_date < #{before}
            ORDER BY snapshot_date DESC LIMIT 1
            """)
    RrRepoDailySnapshot selectNearestBefore(@Param("repoId") Long repoId, @Param("before") LocalDate before);

    /**
     * 取某仓库在 (after, today) 之间最早的一条快照：历史不足 7 天时的兜底。
     * <p>
     * 只在"7 天前没有，但中间断断续续跑过几次"时命中，跨度会比 7 天小，同样按天折算。
     */
    @Select("""
            SELECT * FROM rr_repo_daily_snapshot
            WHERE repo_id = #{repoId} AND snapshot_date > #{after} AND snapshot_date < #{today}
            ORDER BY snapshot_date ASC LIMIT 1
            """)
    RrRepoDailySnapshot selectEarliestAfter(@Param("repoId") Long repoId,
                                            @Param("after") LocalDate after,
                                            @Param("today") LocalDate today);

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

    /**
     * 一批仓库在 [from, to] 区间内的快照（评分榜单行里的迷你星标折线用）。
     * <p>
     * 为什么是"一次 IN 查询 + 时间窗"，而不是每行调一次 selectByRepoAndDate 再取最近 30 条：
     * 榜单 10 行就是 10 次往返，而且"每条各取最近 N 条"在纯 SQL 里要开窗口函数（ROW_NUMBER），
     * 这里窗口本身就够用——榜单只关心"最近一个月涨得怎样"，把 30 天内的行全取回来即可，
     * 90 个仓库 × 30 天也就两千多行，一次捞回内存再按 repo_id 分组比什么写法都简单。
     * <p>
     * 为什么同时限 to：用户在看历史某天的榜单时，那天的折线不该画到"未来"的快照，
     * 否则同一行的"当前星数"和线尾对不上。
     * <p>
     * 只查四列：raw_payload 是整包 JSON，画线用不到，带上它纯属浪费带宽。
     * ORDER BY 里 repo_id 在前，Java 侧顺序遍历就能得到"每个仓库内部按日期升序"的列表，不用二次排序。
     */
    @Select("""
            <script>
            SELECT repo_id, snapshot_date, star_count, star_increment_1d
            FROM rr_repo_daily_snapshot
            WHERE snapshot_date &gt;= #{from}
              AND snapshot_date &lt;= #{to}
              AND repo_id IN
              <foreach collection="repoIds" item="id" open="(" separator="," close=")">#{id}</foreach>
            ORDER BY repo_id ASC, snapshot_date ASC
            </script>
            """)
    List<RrRepoDailySnapshot> selectStarSeries(@Param("repoIds") List<Long> repoIds,
                                               @Param("from") LocalDate from,
                                               @Param("to") LocalDate to);
}