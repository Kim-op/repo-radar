# RepoRadar · 开源项目雷达

独立学习原型：每天从 GitHub 筛选 10 个值得学习的开源项目，基于快照、README、Issue、PR、Commit 证据生成「项目观察卡 + 排障案例」，以推文流展示。

> 非线上产品，无真实用户；对 GitHub 全程只读；模型只归纳，无证据不下结论。

## 目录结构

```
repo-radar/
├── docs/                       项目约定、需求分析、模块顺序、接口文档规范、设计决策
├── sql/                        建表脚本（按版本号）
├── repo-radar-server/          后端 Spring Boot 3 / Java 17 / MyBatis Flex
│   └── src/main/java/com/reporadar/
│       ├── common/             统一返回、错误码、全局异常、健康检查
│       ├── config/             自定义配置、Redis、Caffeine、异步线程池
│       ├── client/github/      GitHub 只读客户端
│       └── modules/            业务模块，按开发顺序逐个填充
│           ├── collect/        M1 采集
│           ├── clean/          M2 清洗去重
│           ├── score/          M3 评分筛选
│           ├── issuecase/      M5 排障分析
│           ├── article/        M4 项目卡生成
│           ├── feed/           M6 推文展示接口
│           ├── admin/          M8 审核后台接口
│           └── feedback/       M7 反馈闭环
└── repo-radar-web/             前端 Vue 3 + Vite + Element Plus
```

## 本地运行

### 前置环境

- JDK 17+、Maven 3.9+
- Node 18+
- MySQL 8.x（库名 `repo_radar`）
- Redis（第一版可先不启动，用到限流/二级缓存时再起）

### 1. 初始化数据库

```bash
mysql -uroot -p < sql/V1__init_schema.sql
```

### 2. 启动后端（端口 8089）

```bash
cd repo-radar-server
# 数据库口令通过环境变量传入，不写进代码
# PowerShell:  $env:DB_PASSWORD="你的密码"
mvn spring-boot:run
```

验证：打开 http://127.0.0.1:8089/api/health ，`db` 字段为 `UP` 即连通。

接口文档：http://127.0.0.1:8089/doc.html （Knife4j，按模块分成 8 个分组，规范见 `docs/04-接口文档规范.md`）

可选环境变量：

| 变量 | 说明 |
| --- | --- |
| `DB_URL` / `DB_USER` / `DB_PASSWORD` | 数据库连接 |
| `GITHUB_TOKEN` | GitHub 只读 Token，不填走匿名配额 |
| `LLM_BASE_URL` / `LLM_API_KEY` / `LLM_MODEL` | 大模型（OpenAI 兼容协议） |

### 3. 启动前端（端口 5174，`/api` 代理到后端）

```bash
cd repo-radar-web
npm install
npm run dev
```

## 开发节奏

一个模块做完再做下一个，每个模块单独 Git 提交。顺序与验收见 `docs/03-模块划分与开发顺序.md`。
