-- ============================================================================
-- V3：历史入选统计表（挂在 M3 评分上）
--
-- 为什么单独一张表，而不是每次现查 rr_repo_score：
--   ① "每个仓库历史上入选过几次"要扫全表再 GROUP BY，日子一多，每次打开页面都要全表算一遍；
--   ② 口径只能有一套。统计口径（selected = 1 的不同日期数）写在这张表的生成 SQL 里，
--      谁改评分算法都绕不过它，不会出现"页面一套算法、报表另一套算法"；
--   ③ 物化结果可以整表重算（POST /api/score/select-stat/rebuild），
--      不存在"增量加错了改不回来"的死结。
--
-- 为什么不用 selected_count 自增：
--   同一天重跑评分会改变入选名单（有人进、有人掉出去），自增只能加不能减，
--   重跑两次数字就废了。所以是每轮评分结束后按 rr_repo_score 的真值整表重算，
--   幂等、可回滚、和评分表永远一致。
-- ============================================================================

CREATE TABLE IF NOT EXISTS rr_repo_select_stat (
    repo_id             BIGINT UNSIGNED NOT NULL COMMENT '仓库 ID，对应 rr_repo.id，一仓一行',
    selected_count      INT             NOT NULL DEFAULT 0 COMMENT '历史累计入选次数（= selected=1 的不同评分日期数）',
    first_selected_date DATE            NULL COMMENT '第一次入选的日期',
    last_selected_date  DATE            NULL COMMENT '最近一次入选的日期',
    update_time         DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP
                                        ON UPDATE CURRENT_TIMESTAMP COMMENT '统计刷新时间',
    PRIMARY KEY (repo_id),
    -- 页面按"入选次数降序"展示，这个索引就是给它用的
    KEY idx_selected_count (selected_count)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci COMMENT ='仓库历史入选统计（rr_repo_score 的物化结果）';
