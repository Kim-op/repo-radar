-- ============================================================
-- V5：「读过」从"纯手点"改成"自动判定 + 手动覆盖"
-- ------------------------------------------------------------
-- 背景：M7 最初只有手点，结果书架里「读过」永远是 0——读文章没有"完成"这个动作，
--      读者读完直接跳到下一条，不会回来补一个标记。于是加两条：
--      ① 停留 / 滚到底 → 系统自动记一条 READ（is_auto=1）
--      ② 用户明确点掉「读过」→ 记进 rr_user_read_optout，自动逻辑之后不再写        */
-- 菜单：
--   1. rr_user_feedback 加 is_auto，区分"系统记的"和"我自己点的"（统计要分开报）
--   2. 新建 rr_user_read_optout，存用户的否定，避免"取消了下次又自动打回来"
-- ============================================================

ALTER TABLE rr_user_feedback
    ADD COLUMN is_auto TINYINT(1) NOT NULL DEFAULT 0
        COMMENT '1=系统自动判定（停留/滚到底写入），0=用户手点' AFTER feedback_date;

CREATE TABLE IF NOT EXISTS rr_user_read_optout
(
    id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    user_id     VARCHAR(128)    NOT NULL COMMENT '用户标识，第一期可匿名',
    repo_id     BIGINT UNSIGNED NOT NULL COMMENT '仓库 ID',
    create_time DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_read_optout (user_id, repo_id),
    KEY idx_read_optout_repo (repo_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='用户明确取消过「读过」的仓库：自动判定不再写';
