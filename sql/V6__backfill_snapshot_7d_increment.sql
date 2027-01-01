-- ============================================================================
-- V6__backfill_snapshot_7d_increment.sql
--
-- 修复历史快照表 rr_repo_daily_snapshot 的 star_increment_7d / fork_increment_7d
-- 因「只认正好 7 天前那一天的基线」而静默为 0 的问题。
--
-- 背景与实测过程见 docs/26-评分集体掉档-7日增量基线.md（2027-01-01 评分集体掉档）。
--
-- 适用场景：
--   1. 从旧版本（仅精确 -7 天基线）升级到含 SnapshotBaseline 三级基线的版本；
--   2. 本机手动跑采集、停过一天、GitHub 限流跳过，导致历史快照缺基线、增量列全 0。
--   全新库（V1~V5 建表后直接用新代码采集）不需要执行本脚本；执行了也幂等、无副作用。
--
-- 默认只修复事故日 2027-01-01（@target_date）。要修其他日期：
--   把 @target_date 改成对应日期后单独执行，并在执行后重跑该日评分；
--   不要在不重跑历史评分的情况下把 @target_date 设为 NULL 全量重算——
--   历史快照的增量被统一口径重写后，旧日期的 rr_repo_score 不会自动跟着变。
--
-- 口径（必须与 modules/collect/rule/SnapshotBaseline.java 保持一致）：
--   基线优先级（只在 span 3~28 天的合法基线里选）：
--     ① 正好 7 天前的快照（span=7，取原始差值）；
--     ② 7 天前之前最近的一条（span 8~28，按 增量 × 7 / span 折算，取日期最近者）；
--     ③ 7 天窗口内最早的一条（span 3~6，同样折算，取日期最早者）。
--   span < 3 或 > 28 不折算，保留原值（通常为 0）。
--   新建不满 7 天的仓库（rr_repo.github_created_at 距今 0~7 天）且没有任何
--   span 3~28 的可用基线时，累计 star/fork 就是窗口内增量（SnapshotBaseline.newborn）。
--
-- 执行前建议备份（派生列，无法从本表反推旧值）：
--   mysqldump --host=127.0.0.1 --user=root --password=*** --default-character-set=utf8mb4 \
--     --database=repo_radar rr_repo_daily_snapshot > sql/backup/snapshot-before-v6.sql
--
-- 执行后必须做的应用层动作（SQL 无法替代）：
--   1. 重跑受影响日期的评分（幂等，原地重写 rr_repo_score）：
--        POST /api/score/run?date=2027-01-01
--   2. 若刊期是用旧评分选出的，刊期条目顺位/落榜集合可能与新分数不一致，
--      需在审核后台下架后重新生成/重排（见 docs/26 第 4 节、docs/27）。
--
-- 幂等性：两列是用快照总量重算的派生值，可重复执行，结果一致；
--         临时表 tmp_v6_base 用 DROP TEMPORARY TABLE IF EXISTS 清理。
-- 回滚：本脚本不删除任何行；如需恢复旧值，使用执行前的 mysqldump 备份。
-- ============================================================================

-- 只修复指定日期（默认事故日）；设为 NULL 会处理全部快照日期（需逐日期重跑评分，见文件头警告）。
SET @target_date = '2027-01-01';

DROP TEMPORARY TABLE IF EXISTS tmp_v6_base;

-- 每条目标快照在「合法 span 3~28」的基线中，按 ① 精确 7 天 → ② 之前最近 → ③ 窗口最早
-- 的优先级选出唯一一个基线行（star/fork 必须来自同一行，不能分别取）。
CREATE TEMPORARY TABLE tmp_v6_base AS
SELECT sid, bid
  FROM (
        SELECT s.id AS sid,
               b.id AS bid,
               CASE
                 WHEN DATEDIFF(s.snapshot_date, b.snapshot_date) = 7 THEN 1
                 WHEN b.snapshot_date < DATE_SUB(s.snapshot_date, INTERVAL 7 DAY) THEN 2
                 ELSE 3
               END AS prio,
               ROW_NUMBER() OVER (
                 PARTITION BY s.id
                 ORDER BY
                   CASE
                     WHEN DATEDIFF(s.snapshot_date, b.snapshot_date) = 7 THEN 1
                     WHEN b.snapshot_date < DATE_SUB(s.snapshot_date, INTERVAL 7 DAY) THEN 2
                     ELSE 3
                   END,
                   -- 优先级 ②：span 越小（日期越近）越靠前
                   CASE WHEN b.snapshot_date < DATE_SUB(s.snapshot_date, INTERVAL 7 DAY)
                        THEN DATEDIFF(s.snapshot_date, b.snapshot_date) END ASC,
                   -- 优先级 ③：span 越大（日期越早）越靠前
                   CASE WHEN b.snapshot_date >= DATE_SUB(s.snapshot_date, INTERVAL 7 DAY)
                        THEN DATEDIFF(s.snapshot_date, b.snapshot_date) END DESC
               ) AS rn
          FROM rr_repo_daily_snapshot s
          JOIN rr_repo_daily_snapshot b
            ON b.repo_id = s.repo_id
           AND b.id <> s.id
           AND DATEDIFF(s.snapshot_date, b.snapshot_date) BETWEEN 3 AND 28
         WHERE (@target_date IS NULL OR s.snapshot_date = @target_date)
       ) ranked
 WHERE rn = 1;

-- 规则一：按选中的基线折算 7 日增量（span=7 取原值，其余 ×7/span 四舍五入；临时表已保证 span 合法）。
UPDATE rr_repo_daily_snapshot t
  JOIN tmp_v6_base x ON x.sid = t.id
  JOIN rr_repo_daily_snapshot b ON b.id = x.bid
   SET t.star_increment_7d = CASE
           WHEN DATEDIFF(t.snapshot_date, b.snapshot_date) = 7
             THEN t.star_count - b.star_count
           ELSE ROUND((t.star_count - b.star_count) * 7 / DATEDIFF(t.snapshot_date, b.snapshot_date))
         END,
       t.fork_increment_7d = CASE
           WHEN DATEDIFF(t.snapshot_date, b.snapshot_date) = 7
             THEN t.fork_count - b.fork_count
           ELSE ROUND((t.fork_count - b.fork_count) * 7 / DATEDIFF(t.snapshot_date, b.snapshot_date))
         END;

-- 规则二（newborn 兜底）：建仓 0~7 天、且没有任何 span 3~28 可用基线的仓库，
-- 累计 star/fork 即窗口内增量。LEFT JOIN 派生表物化基线集合，避开同表更新限制。
UPDATE rr_repo_daily_snapshot t
  JOIN rr_repo r ON r.id = t.repo_id
  LEFT JOIN (
        SELECT DISTINCT s.id AS sid
          FROM rr_repo_daily_snapshot s
          JOIN rr_repo_daily_snapshot b
            ON b.repo_id = s.repo_id
           AND b.id <> s.id
           AND b.snapshot_date BETWEEN DATE_SUB(s.snapshot_date, INTERVAL 28 DAY)
                                   AND DATE_SUB(s.snapshot_date, INTERVAL 3 DAY)
         WHERE (@target_date IS NULL OR s.snapshot_date = @target_date)
       ) has_base ON has_base.sid = t.id
   SET t.star_increment_7d = t.star_count,
       t.fork_increment_7d = t.fork_count
 WHERE (@target_date IS NULL OR t.snapshot_date = @target_date)
   AND r.github_created_at >= DATE_SUB(t.snapshot_date, INTERVAL 7 DAY)
   AND has_base.sid IS NULL;

DROP TEMPORARY TABLE IF EXISTS tmp_v6_base;

-- 校验（人工执行时查看；期望：目标日期 pos7 明显大于 0，且不存在 span<3 的折算行）：
-- SELECT snapshot_date,
--        COUNT(*) AS total,
--        SUM(star_increment_7d > 0) AS positive_star7,
--        ROUND(AVG(star_increment_7d), 1) AS avg_star7
--   FROM rr_repo_daily_snapshot
--  WHERE (@target_date IS NULL OR snapshot_date = @target_date)
--  GROUP BY snapshot_date
--  ORDER BY snapshot_date;
