-- =====================================================================
-- V7 · 项目卡增加「速读」三条（卡片上不点开就能判断值不值得读）
-- =====================================================================
-- 背景：
--   卡片原来只有 one_line_intro（40~80 字定位）和三个标签，读者要判断"要不要读"，
--   缺的是中间那层一句一句的实质信息（它做什么 / 最值得看哪处 / 上手门槛或已知坑）。
--   速读固定 3 条短句，随 WRITER_V2 一起产出，和卡片同一次 LLM 调用（+~60 token/卡）。
--
-- 兼容：
--   - 允许 NULL：历史卡（WRITER_V1 产出）没有该字段，前端整块不渲染，瀑布流高度自适应；
--   - 回填走"平行压缩"（用已通过审核的 intro/highlights/caution 压 3 条），不重跑整链，
--     避免回填把已发布刊期的分数与卡片重写一遍。
--
-- 幂等：
--   ALTER 前先查 information_schema，加过就跳过，重复执行不报错。
-- =====================================================================

SET @has_col := (
    SELECT COUNT(*)
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'rr_repo_article'
      AND column_name = 'quick_read_json'
);

SET @ddl := IF(
    @has_col = 0,
    'ALTER TABLE rr_repo_article ADD COLUMN quick_read_json JSON NULL COMMENT ''速读三条（JSON 数组，每条不超过 22 字）'' AFTER highlights_json',
    'SELECT ''quick_read_json 已存在，跳过'' AS skip_msg'
);

PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 校验：列已就位、历史卡该字段为 NULL（不是空数组，方便区分"没生成"和"生成了但内容空"）
SELECT column_name, data_type, is_nullable, column_comment
FROM information_schema.columns
WHERE table_schema = DATABASE()
  AND table_name = 'rr_repo_article'
  AND column_name = 'quick_read_json';

SELECT COUNT(*) AS total_cards,
       SUM(quick_read_json IS NULL) AS without_quick_read
FROM rr_repo_article;
