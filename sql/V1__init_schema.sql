-- ============================================================
-- RepoRadar V1 初始化脚本（来源：库表设计初版）
-- 适用：MySQL 8.x / InnoDB / utf8mb4，表前缀 rr_
-- 执行方式：mysql -uroot -p < sql/V1__init_schema.sql
-- ============================================================
CREATE DATABASE IF NOT EXISTS repo_radar
       DEFAULT CHARACTER SET utf8mb4
       COLLATE utf8mb4_general_ci;
   
   USE repo_radar;
   -- ============================================================
   -- RepoRadar 初版建表脚本
   -- 范围：仓库采集、评分、Issue/PR/Commit、内容生成、任务、反馈
   -- ============================================================
   
   -- 1. 仓库基础信息
   CREATE TABLE rr_repo (
       id                      BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
       github_repo_id          BIGINT UNSIGNED NOT NULL COMMENT 'GitHub 仓库 ID',
       full_name               VARCHAR(255) NOT NULL COMMENT 'owner/repo',
       owner_login             VARCHAR(128) NOT NULL COMMENT '仓库所有者',
       repo_name               VARCHAR(128) NOT NULL COMMENT '仓库名称',
       html_url                VARCHAR(512) NOT NULL COMMENT '仓库地址',
       description             TEXT NULL COMMENT '仓库描述',
       homepage                VARCHAR(512) NULL COMMENT '项目主页',
       language                VARCHAR(64) NULL COMMENT '主要语言',
       license_key             VARCHAR(64) NULL COMMENT '许可证标识',
       default_branch          VARCHAR(128) NULL COMMENT '默认分支',
       is_fork                 TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否 Fork',
       is_archived             TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否归档',
       is_disabled             TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否禁用',
       star_count              INT NOT NULL DEFAULT 0 COMMENT '最近一次 Star 数',
       fork_count              INT NOT NULL DEFAULT 0 COMMENT '最近一次 Fork 数',
       open_issue_count        INT NOT NULL DEFAULT 0 COMMENT '开放 Issue 数',
       pushed_at               DATETIME NULL COMMENT '最近推送时间',
       github_created_at       DATETIME NULL COMMENT 'GitHub 创建时间',
       github_updated_at       DATETIME NULL COMMENT 'GitHub 更新时间',
       first_seen_at           DATETIME NOT NULL COMMENT '首次进入候选时间',
       last_seen_at            DATETIME NOT NULL COMMENT '最近进入候选时间',
       create_time             DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
       update_time             DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
       deleted                 TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除',
       PRIMARY KEY (id),
       UNIQUE KEY uk_github_repo_id (github_repo_id),
       UNIQUE KEY uk_full_name (full_name),
       KEY idx_language (language),
       KEY idx_archived (is_archived)
   ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='仓库基础信息';
   
   -- 2. 仓库每日快照
   CREATE TABLE rr_repo_daily_snapshot (
       id                      BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
       repo_id                 BIGINT UNSIGNED NOT NULL COMMENT '仓库 ID',
       snapshot_date           DATE NOT NULL COMMENT '快照日期',
       star_count              INT NOT NULL DEFAULT 0 COMMENT '当日 Star 数',
       fork_count              INT NOT NULL DEFAULT 0 COMMENT '当日 Fork 数',
       open_issue_count        INT NOT NULL DEFAULT 0 COMMENT '当日开放 Issue 数',
       star_increment_1d       INT NOT NULL DEFAULT 0 COMMENT '近 1 天新增 Star',
       star_increment_7d       INT NOT NULL DEFAULT 0 COMMENT '近 7 天新增 Star',
       fork_increment_7d       INT NOT NULL DEFAULT 0 COMMENT '近 7 天新增 Fork',
       contributor_count       INT NULL COMMENT '贡献者数量',
       release_count_90d       INT NULL COMMENT '近 90 天 Release 数',
       commit_count_30d        INT NULL COMMENT '近 30 天提交数',
       pr_merged_count_30d     INT NULL COMMENT '近 30 天合并 PR 数',
       issue_closed_count_30d  INT NULL COMMENT '近 30 天关闭 Issue 数',
       pushed_at               DATETIME NULL COMMENT '最近推送时间',
       raw_payload             JSON NULL COMMENT 'GitHub 返回的原始摘要',
       create_time             DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
       PRIMARY KEY (id),
       UNIQUE KEY uk_repo_date (repo_id, snapshot_date),
       KEY idx_snapshot_date (snapshot_date)
   ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='仓库每日快照';
   
   -- 3. 候选池
   CREATE TABLE rr_repo_candidate (
       id                      BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
       repo_id                 BIGINT UNSIGNED NOT NULL COMMENT '仓库 ID',
       candidate_date          DATE NOT NULL COMMENT '候选日期',
       source_type             VARCHAR(32) NOT NULL COMMENT '来源：TRENDING/SEARCH/MANUAL',
       source_rank             INT NULL COMMENT '来源榜单原始排名',
       source_keyword          VARCHAR(255) NULL COMMENT '搜索关键词',
       raw_payload             JSON NULL COMMENT '候选原始数据',
       create_time             DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
       PRIMARY KEY (id),
       UNIQUE KEY uk_repo_candidate_date (repo_id, candidate_date),
       KEY idx_candidate_date (candidate_date)
   ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='每日候选仓库';
   
   -- 4. 评分结果
   CREATE TABLE rr_repo_score (
       id                      BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
       repo_id                 BIGINT UNSIGNED NOT NULL COMMENT '仓库 ID',
       score_date              DATE NOT NULL COMMENT '评分日期',
       heat_score              DECIMAL(6,2) NOT NULL DEFAULT 0 COMMENT '热度分',
       health_score            DECIMAL(6,2) NOT NULL DEFAULT 0 COMMENT '健康分',
       learning_score          DECIMAL(6,2) NOT NULL DEFAULT 0 COMMENT '学习价值分',
       risk_penalty            DECIMAL(6,2) NOT NULL DEFAULT 0 COMMENT '风险扣分',
       total_score             DECIMAL(6,2) NOT NULL DEFAULT 0 COMMENT '总分',
       score_rule_version      VARCHAR(32) NOT NULL COMMENT '评分规则版本',
       score_detail            JSON NULL COMMENT '分项计算明细',
       selected                TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否入选当日 10 个',
       create_time             DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
       PRIMARY KEY (id),
       UNIQUE KEY uk_repo_score_date_version (repo_id, score_date, score_rule_version),
       KEY idx_score_date_total (score_date, total_score),
       KEY idx_selected (selected)
   ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='仓库评分';
   
   -- 5. README 快照
   CREATE TABLE rr_repo_readme (
       id                      BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
       repo_id                 BIGINT UNSIGNED NOT NULL COMMENT '仓库 ID',
       branch                  VARCHAR(128) NOT NULL COMMENT '分支',
       commit_sha              VARCHAR(64) NOT NULL COMMENT 'README 对应提交',
       content_text            MEDIUMTEXT NULL COMMENT 'README 文本',
       content_hash            CHAR(64) NOT NULL COMMENT '内容 SHA-256',
       source_url              VARCHAR(512) NULL COMMENT '原始地址',
       fetch_status            VARCHAR(32) NOT NULL COMMENT 'SUCCESS/FAILED/EMPTY',
       error_message           VARCHAR(1000) NULL COMMENT '失败原因',
       fetched_at              DATETIME NOT NULL COMMENT '拉取时间',
       create_time             DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
       PRIMARY KEY (id),
       UNIQUE KEY uk_repo_commit (repo_id, commit_sha),
       KEY idx_content_hash (content_hash)
   ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='README 快照';
   
   -- 6. Issue
   CREATE TABLE rr_issue (
       id                      BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
       repo_id                 BIGINT UNSIGNED NOT NULL COMMENT '仓库 ID',
       github_issue_id         BIGINT UNSIGNED NOT NULL COMMENT 'GitHub Issue ID',
       issue_number            INT NOT NULL COMMENT 'Issue 编号',
       title                   VARCHAR(1000) NOT NULL COMMENT '标题',
       body_text               MEDIUMTEXT NULL COMMENT '正文',
       state                   VARCHAR(16) NOT NULL COMMENT 'OPEN/CLOSED',
       state_reason            VARCHAR(32) NULL COMMENT '关闭原因',
       author_login            VARCHAR(128) NULL COMMENT '提出人',
       labels_json              JSON NULL COMMENT '标签',
       comment_count           INT NOT NULL DEFAULT 0 COMMENT '评论数',
       created_at              DATETIME NULL COMMENT '创建时间',
       updated_at              DATETIME NULL COMMENT '更新时间',
       closed_at               DATETIME NULL COMMENT '关闭时间',
       raw_payload             JSON NULL COMMENT '原始数据',
       create_time             DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
       update_time             DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
       PRIMARY KEY (id),
       UNIQUE KEY uk_github_issue_id (github_issue_id),
       UNIQUE KEY uk_repo_issue_number (repo_id, issue_number),
       KEY idx_state (state),
       KEY idx_closed_at (closed_at)
   ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='仓库 Issue';
   
   -- 7. Issue 评论
   CREATE TABLE rr_issue_comment (
       id                      BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
       issue_id                BIGINT UNSIGNED NOT NULL COMMENT 'Issue 主键',
       github_comment_id       BIGINT UNSIGNED NOT NULL COMMENT 'GitHub 评论 ID',
       author_login            VARCHAR(128) NULL COMMENT '评论人',
       comment_text            MEDIUMTEXT NOT NULL COMMENT '评论内容',
       created_at              DATETIME NULL COMMENT '评论时间',
       updated_at              DATETIME NULL COMMENT '更新时间',
       raw_payload             JSON NULL COMMENT '原始数据',
       create_time             DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
       PRIMARY KEY (id),
       UNIQUE KEY uk_github_comment_id (github_comment_id),
       KEY idx_issue_id (issue_id)
   ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='Issue 评论';
   
   -- 8. Pull Request
   CREATE TABLE rr_pull_request (
       id                      BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
       repo_id                 BIGINT UNSIGNED NOT NULL COMMENT '仓库 ID',
       github_pr_id            BIGINT UNSIGNED NOT NULL COMMENT 'GitHub PR ID',
       pr_number               INT NOT NULL COMMENT 'PR 编号',
       title                   VARCHAR(1000) NOT NULL COMMENT '标题',
       body_text               MEDIUMTEXT NULL COMMENT '正文',
       state                   VARCHAR(16) NOT NULL COMMENT 'OPEN/CLOSED',
       merged                  TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否合并',
       author_login            VARCHAR(128) NULL COMMENT '提交人',
       base_branch             VARCHAR(128) NULL COMMENT '目标分支',
       head_branch             VARCHAR(128) NULL COMMENT '源分支',
       merge_commit_sha        VARCHAR(64) NULL COMMENT '合并提交 SHA',
       created_at              DATETIME NULL COMMENT '创建时间',
       updated_at              DATETIME NULL COMMENT '更新时间',
       closed_at               DATETIME NULL COMMENT '关闭时间',
       merged_at               DATETIME NULL COMMENT '合并时间',
       raw_payload             JSON NULL COMMENT '原始数据',
       create_time             DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
       update_time             DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
       PRIMARY KEY (id),
       UNIQUE KEY uk_github_pr_id (github_pr_id),
       UNIQUE KEY uk_repo_pr_number (repo_id, pr_number),
       KEY idx_merged (merged),
       KEY idx_merged_at (merged_at)
   ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='Pull Request';
   
   -- 9. Commit
   CREATE TABLE rr_commit (
       id                      BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
       repo_id                 BIGINT UNSIGNED NOT NULL COMMENT '仓库 ID',
       commit_sha              VARCHAR(64) NOT NULL COMMENT '提交 SHA',
       message                 TEXT NOT NULL COMMENT '提交信息',
       author_name             VARCHAR(128) NULL COMMENT '提交作者',
       author_email            VARCHAR(255) NULL COMMENT '作者邮箱',
       committed_at            DATETIME NULL COMMENT '提交时间',
       parent_sha               VARCHAR(64) NULL COMMENT '父提交',
       raw_payload             JSON NULL COMMENT '原始数据',
       create_time             DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
       PRIMARY KEY (id),
       UNIQUE KEY uk_repo_commit_sha (repo_id, commit_sha),
       KEY idx_committed_at (committed_at)
   ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='Commit';
   
   -- 10. PR 修改文件
   CREATE TABLE rr_pr_file (
       id                      BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
       pr_id                   BIGINT UNSIGNED NOT NULL COMMENT 'PR 主键',
       commit_sha              VARCHAR(64) NULL COMMENT '关联提交',
       filename                VARCHAR(1000) NOT NULL COMMENT '文件路径',
       status                  VARCHAR(32) NULL COMMENT 'added/modified/removed',
       additions               INT NOT NULL DEFAULT 0 COMMENT '新增行数',
       deletions               INT NOT NULL DEFAULT 0 COMMENT '删除行数',
       change_count            INT NOT NULL DEFAULT 0 COMMENT '变更行数',
       patch_text              MEDIUMTEXT NULL COMMENT 'diff 片段',
       create_time             DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
       PRIMARY KEY (id),
       KEY idx_pr_id (pr_id),
       KEY idx_filename (filename(255))
   ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='PR 修改文件';
   
   -- 11. Issue-PR 关系
   CREATE TABLE rr_issue_pr_link (
       id                      BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
       issue_id                BIGINT UNSIGNED NOT NULL COMMENT 'Issue 主键',
       pr_id                   BIGINT UNSIGNED NOT NULL COMMENT 'PR 主键',
       link_type               VARCHAR(32) NOT NULL COMMENT 'REFERENCE/KEYWORD/TIME_MODULE/MANUAL',
       confidence_level        VARCHAR(16) NOT NULL COMMENT 'STRONG/MEDIUM/WEAK/NONE',
       evidence_text           VARCHAR(2000) NULL COMMENT '关系证据',
       create_time             DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
       PRIMARY KEY (id),
       UNIQUE KEY uk_issue_pr (issue_id, pr_id),
       KEY idx_confidence (confidence_level)
   ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='Issue 与 PR 关系';
   
   -- 12. 排障案例
   CREATE TABLE rr_issue_case (
       id                      BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
       repo_id                 BIGINT UNSIGNED NOT NULL COMMENT '仓库 ID',
       issue_id                BIGINT UNSIGNED NOT NULL COMMENT 'Issue 主键',
       pr_id                   BIGINT UNSIGNED NULL COMMENT '关联 PR',
       case_title              VARCHAR(500) NOT NULL COMMENT '案例标题',
       problem_summary         TEXT NULL COMMENT '问题现象',
       root_cause              TEXT NULL COMMENT '根因',
       fix_summary             TEXT NULL COMMENT '修复方式',
       module_name             VARCHAR(255) NULL COMMENT '涉及模块',
       problem_type            VARCHAR(64) NULL COMMENT '问题类型',
       fix_status              VARCHAR(32) NOT NULL COMMENT 'CONFIRMED/INFERRED/UNRESOLVED/INSUFFICIENT',
       confidence_level        VARCHAR(16) NOT NULL COMMENT 'STRONG/MEDIUM/WEAK/NONE',
       learning_value          TEXT NULL COMMENT '学习价值',
       writer_model_version    VARCHAR(64) NULL COMMENT 'Writer 模型版本',
       critic_model_version    VARCHAR(64) NULL COMMENT 'Critic 模型版本',
       review_status           VARCHAR(32) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/APPROVED/REJECTED',
       create_time             DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
       update_time             DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
       PRIMARY KEY (id),
       UNIQUE KEY uk_issue_case (issue_id),
       KEY idx_repo_id (repo_id),
       KEY idx_problem_type (problem_type),
       KEY idx_fix_status (fix_status),
       KEY idx_review_status (review_status)
   ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='Issue 排障案例';
   
   -- 13. 案例证据
   CREATE TABLE rr_issue_case_evidence (
       id                      BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
       case_id                 BIGINT UNSIGNED NOT NULL COMMENT '案例主键',
       evidence_type           VARCHAR(32) NOT NULL COMMENT 'ISSUE/COMMENT/PR/COMMIT/PR_FILE/RELEASE',
       source_id               BIGINT UNSIGNED NULL COMMENT '来源主键',
       source_url              VARCHAR(512) NULL COMMENT '来源地址',
       quote_text              TEXT NULL COMMENT '引用片段',
       evidence_order          INT NOT NULL DEFAULT 0 COMMENT '展示顺序',
       create_time             DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
       PRIMARY KEY (id),
       KEY idx_case_id (case_id),
       KEY idx_evidence_type (evidence_type)
   ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='排障案例证据';
   
   -- 14. 每日刊期
   CREATE TABLE rr_daily_issue (
       id                      BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
       issue_date              DATE NOT NULL COMMENT '刊期日期',
       title                   VARCHAR(255) NOT NULL COMMENT '刊期标题',
       subtitle                VARCHAR(500) NULL COMMENT '副标题',
       publish_status          VARCHAR(32) NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT/REVIEWING/PUBLISHED/OFFLINE',
       published_at            DATETIME NULL COMMENT '发布时间',
       create_time             DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
       update_time             DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
       PRIMARY KEY (id),
       UNIQUE KEY uk_issue_date (issue_date),
       KEY idx_publish_status (publish_status)
   ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='每日刊期';
   
   -- 15. 刊期项目
   CREATE TABLE rr_daily_issue_item (
       id                      BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
       daily_issue_id          BIGINT UNSIGNED NOT NULL COMMENT '刊期 ID',
       repo_id                 BIGINT UNSIGNED NOT NULL COMMENT '仓库 ID',
       score_id                BIGINT UNSIGNED NULL COMMENT '评分 ID',
       item_order              INT NOT NULL COMMENT '展示顺序',
       create_time             DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
       PRIMARY KEY (id),
       UNIQUE KEY uk_daily_repo (daily_issue_id, repo_id),
       KEY idx_item_order (item_order)
   ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='刊期项目';
   
   -- 16. 推文内容
   CREATE TABLE rr_repo_article (
       id                      BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
       daily_issue_item_id     BIGINT UNSIGNED NOT NULL COMMENT '刊期项目 ID',
       repo_id                 BIGINT UNSIGNED NOT NULL COMMENT '仓库 ID',
       title                   VARCHAR(500) NOT NULL COMMENT '观点式标题',
       one_line_intro          VARCHAR(1000) NOT NULL COMMENT '一句话定位',
       problem_solved           TEXT NULL COMMENT '解决的问题',
       highlights_json         JSON NULL COMMENT '核心亮点',
       learning_level          VARCHAR(32) NULL COMMENT 'QUICK_READ/CAREFUL_READ/SOURCE_READ',
       suitable_level          VARCHAR(32) NULL COMMENT 'JUNIOR/MIDDLE/SENIOR',
       estimated_time           VARCHAR(64) NULL COMMENT '预计学习时间',
       prerequisites            VARCHAR(1000) NULL COMMENT '前置知识',
       caution_text             TEXT NULL COMMENT '冷静提醒',
       writer_prompt_version    VARCHAR(64) NOT NULL COMMENT 'Writer Prompt 版本',
       writer_model_version     VARCHAR(64) NOT NULL COMMENT 'Writer 模型版本',
       critic_prompt_version    VARCHAR(64) NULL COMMENT 'Critic Prompt 版本',
       critic_model_version     VARCHAR(64) NULL COMMENT 'Critic 模型版本',
       review_status            VARCHAR(32) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/APPROVED/REJECTED',
       reject_reason            VARCHAR(1000) NULL COMMENT '打回原因',
       published_at             DATETIME NULL COMMENT '发布时间',
       create_time             DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
       update_time             DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
       PRIMARY KEY (id),
       UNIQUE KEY uk_daily_item (daily_issue_item_id),
       KEY idx_repo_id (repo_id),
       KEY idx_review_status (review_status)
   ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='项目推文内容';
   
   -- 17. 生成任务
   CREATE TABLE rr_generation_task (
       id                      BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
       task_type               VARCHAR(64) NOT NULL COMMENT 'FETCH_CANDIDATE/CALC_SCORE/FETCH_DETAIL/GENERATE_ARTICLE/GENERATE_CASE/CRITIC',
       biz_type                VARCHAR(32) NULL COMMENT 'DAILY_ISSUE/REPO/ISSUE_CASE',
       biz_id                  BIGINT UNSIGNED NULL COMMENT '业务 ID',
       task_status             VARCHAR(32) NOT NULL DEFAULT 'INIT' COMMENT 'INIT/RUNNING/SUCCESS/FAILED/CANCELED',
       priority                INT NOT NULL DEFAULT 100 COMMENT '优先级',
       retry_count             INT NOT NULL DEFAULT 0 COMMENT '已重试次数',
       max_retry               INT NOT NULL DEFAULT 3 COMMENT '最大重试次数',
       error_message           VARCHAR(2000) NULL COMMENT '错误信息',
       start_time              DATETIME NULL COMMENT '开始时间',
       finish_time             DATETIME NULL COMMENT '结束时间',
       trace_id                VARCHAR(64) NULL COMMENT '链路 ID',
       create_time             DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
       update_time             DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
       PRIMARY KEY (id),
       KEY idx_task_status (task_status),
       KEY idx_task_type (task_type),
       KEY idx_biz (biz_type, biz_id),
       KEY idx_trace_id (trace_id)
   ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='生成与采集任务';
   
   -- 18. 模型调用日志
   CREATE TABLE rr_llm_call_log (
       id                      BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
       task_id                 BIGINT UNSIGNED NULL COMMENT '任务 ID',
       trace_id                VARCHAR(64) NULL COMMENT '链路 ID',
       role_type               VARCHAR(32) NOT NULL COMMENT 'WRITER/CRITIC/CLASSIFIER',
       provider                VARCHAR(64) NOT NULL COMMENT '模型供应商',
       model_name              VARCHAR(128) NOT NULL COMMENT '模型名称',
       prompt_version          VARCHAR(64) NOT NULL COMMENT 'Prompt 版本',
       input_text              MEDIUMTEXT NULL COMMENT '输入内容',
       output_text             MEDIUMTEXT NULL COMMENT '输出内容',
       prompt_tokens           INT NULL COMMENT '输入 Token',
       completion_tokens        INT NULL COMMENT '输出 Token',
       total_tokens            INT NULL COMMENT '总 Token',
       latency_ms              BIGINT NULL COMMENT '耗时',
       call_status             VARCHAR(32) NOT NULL COMMENT 'SUCCESS/FAILED',
       error_message           VARCHAR(2000) NULL COMMENT '错误信息',
       create_time             DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
       PRIMARY KEY (id),
       KEY idx_task_id (task_id),
       KEY idx_trace_id (trace_id),
       KEY idx_model (provider, model_name),
       KEY idx_create_time (create_time)
   ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='模型调用日志';
   
   -- 19. 用户反馈
   CREATE TABLE rr_user_feedback (
       id                      BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
       user_id                 VARCHAR(128) NULL COMMENT '用户标识，第一期可匿名',
       article_id              BIGINT UNSIGNED NULL COMMENT '推文 ID',
       repo_id                 BIGINT UNSIGNED NOT NULL COMMENT '仓库 ID',
       feedback_type           VARCHAR(32) NOT NULL COMMENT 'READ/FAVORITE/READ_LATER/NOT_INTERESTED',
       feedback_date           DATE NOT NULL COMMENT '反馈日期',
       create_time             DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
       PRIMARY KEY (id),
       UNIQUE KEY uk_user_feedback (user_id, repo_id, feedback_type),
       KEY idx_feedback_type (feedback_type),
       KEY idx_feedback_date (feedback_date)
   ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户反馈';

