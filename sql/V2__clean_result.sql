-- ============================================================================
-- V2：清洗结果表（M2）
--
-- 为什么不在 rr_repo_candidate 上加字段：
--   候选表记录的是"采集事实"（谁在什么时候被哪个渠道发现），
--   清洗结果记录的是"分析结论"（按哪套规则、为什么被留下/丢掉）。
--   两类数据生命周期不同：候选是事实，删了就没法复盘；清洗结论可以按规则版本重算。
--   混在一张表里，以后改规则要动事实表，风险高。
--
-- 为什么要有 rule_version：
--   规则会调（阈值、新增规则）。存版本号才能在半年后回答
--   "这个仓库当时为什么没入选"——是数据不行，还是那版规则太严。
-- ============================================================================

CREATE TABLE IF NOT EXISTS rr_repo_clean_result (
    id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    repo_id       BIGINT UNSIGNED NOT NULL COMMENT '仓库 ID，对应 rr_repo.id',
    clean_date    DATE            NOT NULL COMMENT '清洗日期，对应候选的 candidate_date',
    passed        TINYINT(1)      NOT NULL DEFAULT 0 COMMENT '是否通过清洗：1 通过 / 0 拒绝',
    reject_reason VARCHAR(32)     NULL COMMENT '拒绝原因编码，通过时为 NULL',
    reject_detail VARCHAR(512)    NULL COMMENT '拒绝明细：命中哪条规则、实际值是多少',
    rule_version  VARCHAR(32)     NOT NULL COMMENT '清洗规则版本，如 CLEAN_V1',
    create_time   DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    -- 同一个仓库同一天只留一条结论，重跑清洗是"更新"而不是"再插一条"
    UNIQUE KEY uk_repo_clean_date (repo_id, clean_date),
    -- M3 评分要按"日期 + 是否通过"取数据，这个联合索引就是给它用的
    KEY idx_clean_date_passed (clean_date, passed)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci COMMENT ='仓库每日清洗结果';
