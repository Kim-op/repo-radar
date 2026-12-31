-- ============================================================================
-- V4：书架置顶表
--
-- 为什么单独一张表，而不是给 rr_user_feedback 加个 pinned 列：
--   ① 置顶是"仓库级"动作，反馈是"卡片级"动作：一个仓库可能同时被标了
--      「收藏」和「稍后读」，加列会变成两行各存一个 pinned，谁说了算说不清；
--   ② ALTER TABLE ADD COLUMN 在 MySQL 8 里不幂等，重复执行就报错；
--      CREATE TABLE IF NOT EXISTS 天然幂等，脚本重跑安全；
--   ③ 想彻底退掉书架功能，DROP TABLE 这一张就够了，不用回滚别人的列定义。
--
-- 唯一键 (user_id, repo_id)：同一用户同一仓库只有一条置顶记录，
-- 置顶/取消置顶是 INSERT / DELETE，不需要 UPDATE（和 M7 反馈同一个思路）。
-- ============================================================================

CREATE TABLE IF NOT EXISTS rr_shelf_pin (
    id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    user_id     VARCHAR(32)     NOT NULL COMMENT '用户标识，本地版固定 local',
    repo_id     BIGINT UNSIGNED NOT NULL COMMENT '仓库 ID，对应 rr_repo.id',
    create_time DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '置顶时间，书架上按它倒序',
    PRIMARY KEY (id),
    UNIQUE KEY uk_shelf_pin_user_repo (user_id, repo_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci COMMENT = '书架置顶（读者侧，单用户本地版）';
