<div align="center">

# 🛰️ RepoRadar

**Read the issues, not the stars.**

每天从 GitHub 挑 10 个值得读的开源项目，用真实的 Issue / PR / Commit 证据告诉你：它为什么值得读。

[![Java](https://img.shields.io/badge/Java-17-007396?logo=openjdk&logoColor=white)](https://openjdk.org/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.5.3-6DB33F?logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![MyBatis-Flex](https://img.shields.io/badge/MyBatis--Flex-1.10.9-2C5F2D)](https://mybatis-flex.com/)
[![Vue](https://img.shields.io/badge/Vue-3.5-4FC08D?logo=vue.js&logoColor=white)](https://vuejs.org/)
[![Vite](https://img.shields.io/badge/Vite-6-646CFF?logo=vite&logoColor=white)](https://vite.dev/)
[![MySQL](https://img.shields.io/badge/MySQL-8-4479A1?logo=mysql&logoColor=white)](https://www.mysql.com/)
[![LLM](https://img.shields.io/badge/LLM-DeepSeek%20(OpenAI%20API)-4B6EF5)](https://api-docs.deepseek.com/)

</div>

## 这是什么

GitHub Trending 和 star 榜只回答"哪个项目火"，不回答**"我该不该花时间去读它、读了能学到什么、踩过哪些坑"**。

RepoRadar 把这件事拆成一条每天自动跑的流水线：采集候选 → 清洗去重 → 三维评分 → 挖排障证据 → 生成观察卡 → 发布当日刊期，读者打开首页就能看到 10 个带证据的项目。

它不是一个"AI 摘要站"。每条结论都必须挂在可点开的 Issue / PR / Commit 上，模型只负责归纳和表达，**没有证据就不下结论**。

> 个人学习原型，非线上产品，无真实用户；对 GitHub 全程只读；项目自身不刷量、不买卖 star，榜单里的数字全部来自每日快照。

---

## 五个页面

### 1. 今日观察 · `/`

一期 10 张项目卡，先给结论再给理由：编号、本期榜首、总分、仓库名与一句话简介，再往下三条**速读**（它做什么 / 最值得看的一处 / 上手门槛或已知坑），最后一排四个胶囊是阅读深度 / 难度 / 预计投入 / 排障案例数（含其中几条证据充分）。

三条速读由写卡这一步同一次调用产出，读者不点开就能判断值不值得读；关掉 `radar.article.quick-read-enabled` 后整块消失、卡片回到纯简介形态。

顶部一条汇总是本期均分加热度、健康、学习三个维度子分；右栏是小日历、历史常客（累计入选次数）和本期刊期状态——按日切刊期，不写任何"这里为什么这样"的解释句。

<img src="docs/images/01-feed.jpg" alt="今日观察" width="100%" />

### 2. 评分榜单 · `/score`

同一天的**全部候选**都在这儿，不只是入选的 10 个：谁进了、差多少、为什么差。

- 每行左侧是排名、语言、star；右侧是三个子分和总分，中间一条**迷你星标折线**展示最近几天的 star 走势（没有折线的行说明只有 1 条快照，格子照占，右侧分数仍然对齐）
- 前三名给不同的排名色块，其余中性
- 底下还有一块「历史入选榜」：按累计入选次数排的常客，看谁反复值得读
- 支持「重跑评分」：幂等，改完规则权重后原地重算当天

<img src="docs/images/02-score.jpg" alt="评分榜单" width="100%" />

### 3. 项目详情 · `/repo/:id`

单个项目的主场，信息密度最高的一页：

- **星标趋势**：首尾差值、跨了几天、近 7 日增量；只有 1 个快照点时直说「攒到两期以上才会画线」，不画空框
- **我的标记**：读过 / 收藏 / 稍后读 / 不感兴趣，点一次记一次，再点取消；系统自动判定的「读过」旁边会挂一个小字「自动」
- **观察卡**：写项目卡这一步生成——一句话定位 + 速读三条 + 阅读深度 / 适合人群 / 预计投入三个胶囊 + 亮点清单，右上角是生成日期
- **排障案例**：排障证据这一步挖出来的真实案例，每条带证据强度、证据类型（Issue / PR / COMMENT）和原文摘录，链接直达 GitHub

<img src="docs/images/03-detail.jpg" alt="项目详情" width="100%" />

### 4. 我的书架 · `/shelf`

"我留着要看的"和"别再推给我"分开管：

- 一个项目一张卡，收藏 / 读过 / 稍后读聚合成同一行标签，不会因为标了三种就把同一项目刷三遍
- 顶部胶囊按类型筛（全部 / 收藏 / 稍后读 / 读过，各带数量），页头分开报两个数（项目去重 · 标记不去重）
- 可置顶，可按类型单独移出；「不感兴趣」默认不进书架（配置项可恢复）

<img src="docs/images/04-shelf.jpg" alt="我的书架" width="100%" />

### 5. 审核后台 · `/admin`

单人后台，三块东西：

- **一键出刊**：「跑今天的整链」，六步 采集 → 清洗去重 → 评分筛选 → 排障证据 → 写项目卡 → 发布刊期，各步状态实时回显（`RUNNING` / `SUCCESS` / `SKIPPED` / `FAILED`，断在哪一步一眼能看到）；也有定时任务每天 07:00 自动跑
- **刊期**：一天一期，扁卡横排，期数多了默认收起、展开限高滚动，页面不会被卡片埋掉
- **项目行**：按刊期列出 10 个项目行，通过 / 驳回 / 重生成等操作统一右对齐；已发布的刊期要改内容得先下架（页面直接提示「要改内容先下架」）

<img src="docs/images/05-admin.jpg" alt="审核后台" width="100%" />

---

## 一条流水线跑完

```mermaid
flowchart LR
    subgraph GH[GitHub 只读 API]
        A1[search / repos]
        A2[issues / pulls / commits]
    end

    subgraph PIPE[每日整链 · 07:00 或一键出刊]
        S1[01 采集<br/>三档配额候选] --> S2[02 清洗去重<br/>阈值 + 营销壳 + bot]
        S2 --> S3[03 评分筛选<br/>热度/健康/学习 + 风险]
        S3 --> S4[04 排障证据<br/>Issue/PR/Commit → 案例]
        S4 --> S5[05 写项目卡<br/>Writer → Critic 两段式]
        S5 --> S6[06 发布刊期<br/>落库后供前端读取]
    end

    subgraph WEB[Vue3 前端]
        F1[今日观察]
        F2[评分榜单]
        F3[项目详情]
        F4[我的书架]
        F5[审核后台]
    end

    A1 --> S1
    A2 --> S4
    S6 --> F1
    S3 --> F2
    S5 --> F3
    FB[反馈闭环<br/>标记 / 已读判定] --> F4
    F4 -.反馈回流.-> S3
    F5 -.审核 / 下架.-> S6

    DB[(MySQL 8<br/>快照·评分·案例·卡片·刊期·反馈)] --- PIPE
    DB --- WEB
```

**顺序是刻意的**：先有证据（04）才生成卡片（05），卡片只是把已经存在的证据讲清楚，而不是让模型凭空写一段介绍。

| 步骤 | 干什么 | 关键实现 |
| --- | --- | --- |
| 01 采集 | 按「当日新建 / 本周新建 / 近期活跃」三档配额取候选 | 每日快照 upsert，7 日增量按最近基线折算 |
| 02 清洗去重 | 阈值过滤、老仓库剔除、营销文案与 bot 账号识别 | 规则版本 `CLEAN_V1`，阈值全部走配置 |
| 03 评分 | 三维加权 + 风险扣分，排序取前 10 | 规则版本 `SCORE_V1`，每条 reason 落库 |
| 04 排障 | 拉 Issue / PR / Commit，规则打分挑案例 | 每仓库 3 条案例，证据带 URL 与摘录 |
| 05 项目卡 | Writer 首写 → Critic 复核 → 一次修订 | 证据包 6000 字符上限，无证据不下结论 |
| 06 发布刊期 | 刊期骨架、发布、下架、单卡重生成 | 刊期 `DRAFT → REVIEWING → PUBLISHED → OFFLINE`，卡片 `PENDING / APPROVED / REJECTED` |
| 反馈闭环 | 标记、书架、已读自动判定（不进整链，读者侧触发） | 幂等写入 + opt-out 留痕 |

> 内部模块编号（M1~M8）仍保留在代码包名与 `docs/` 文件名里，用于和实现文档对齐；界面上只展示 01~06 的运行顺序，不暴露不连续的模块号。


## 评分不是拍脑袋

总分 = 热度 0.40 + 健康 0.25 + 学习 0.35，再减风险扣分（上限 40）。

| 维度 | 权重 | 子项与权重 | 回答的问题 |
| --- | --- | --- | --- |
| 热度 | 0.40 | 7 日 star 增量 0.8 · fork 传播 0.2 | 最近是不是真的在涨 |
| 健康 | 0.25 | 活跃度 0.5 · Issue 堆积 0.35 · 仓库年龄 0.15 | 还在维护吗，Issue 堵不堵 |
| 学习 | 0.35 | 文档 0.45 · 规模 0.35 · 可读性 0.20 | 读它能不能学到东西 |
| 风险 | 扣分 | 180 / 90 天没推送（-20 / -10）· 无开源协议（-30）· fork 农场（-10）· Issue 洪水（-5）· 7 日涨幅异常（-10），合计封顶 -40 | 这分数是不是假的 |

每个分数都带 `reasons` 文本落库，比如热度归零时会写清「7 日新增 0 star、当日最高 N、对数归一化得 0 分」——分数不对，能顺着 reason 查到是哪一环，而不是对着一个数字猜。

两个踩过的坑写进了代码：

- **7 日增量不能只认「正好 7 天前那一天」**。库里少一天，全体增量归零，热度只剩 fork 那 20%，所有项目集体掉 20 分档。现在改成三级基线（精确 -7 天 → 之前最近一条 → 窗口内最早一条），跨度 3~28 天才折算，建仓不满 7 天的仓库用累计 star 兜底。
- **刷星判据的分母不能用「当前 star」**。新仓库必然「7 日增量 == 当前 star」，旧判据会把所有新项目误杀 -10 分，改成 `starBefore = 当前 - 7 日增量` 再判。

## 证据优先

- 排障证据这一步只读公开接口，按配置限额拉取（每仓库 30 Issue / 20 PR / 20 Commit），先按规则给证据打分，再挑 3 条做案例
- 写项目卡的输入是一个**证据包**，不是网页正文：仓库元信息 + 评分 + 已落库的案例，超长截断
- Critic 复核一次，打回就带着理由重写；打回原因在后台可见，可单卡「重生成」

## 已读：自动判定 + 手动覆盖

点开 ≠ 读过，纯手动又太容易忘。所以两条路并存：

- **自动**：页面可见状态下累计停留 ≥ 25s（切到后台暂停计时），或滚到底（≥90%）后再待 ≥8s
- **手动**：用户亲手点亮/点灭「读过」后，自动判定不再插手；点灭会在 `rr_user_read_optout` 留痕
- 自动加的那条走幂等接口（按「用户 × 仓库」），不是 toggle —— 否则同一仓库打开两次会加一条又删一条互相抵消

## 技术栈

| 层 | 选型 |
| --- | --- |
| 后端 | Java 17 · Spring Boot 3.5.3 · MyBatis-Flex 1.10.9 · HikariCP |
| 存储 | MySQL 8（业务表 + 每日快照）· Redis / Caffeine（依赖与配置预留，暂无业务读写） |
| AI | LangChain4j + OpenAI 兼容协议，默认 DeepSeek（换供应商只改 base-url / model） |
| 文档 | Knife4j 4.4（`/doc.html`，按 11 个模块分组：system / collect / clean / score / issueCase / article / feed / admin / feedback / pipeline / shelf） |
| 前端 | Vue 3.5 · Vite 6 · Vue Router 4 · Axios · Element Plus（全量引入，只借消息提示和少量交互组件，页面样式全部自写） |
| 跑批 | Spring `@Scheduled` 每日 07:00 整链 + 后台手动「一键出刊」 |

## 快速开始

```bash
# 0. 前置：JDK 17+、Maven 3.9+、Node 18+、MySQL 8.x
git clone https://github.com/Kim-op/repo-radar.git
cd repo-radar
```

### 1. 建库建表

```bash
mysql -uroot -p -e "CREATE DATABASE repo_radar DEFAULT CHARSET utf8mb4;"
mysql -uroot -p repo_radar < sql/V1__init_schema.sql
mysql -uroot -p repo_radar < sql/V2__clean_result.sql
mysql -uroot -p repo_radar < sql/V3__repo_select_stat.sql
mysql -uroot -p repo_radar < sql/V4__shelf_pin.sql
mysql -uroot -p repo_radar < sql/V5__feedback_auto_read.sql
```

### 2. 本地私有配置

口令和令牌只写在 `repo-radar-server/src/main/resources/application-local.yml`（已被 `.gitignore` 排除，别人 clone 下来不建这个文件也能启动）：

```yaml
spring:
  datasource:
    password: 你的数据库口令
radar:
  github:
    token: ghp_xxx        # 不填也能跑，走匿名配额（每小时 60 次）
  llm:
    api-key: sk-xxx       # OpenAI 兼容协议的 key，默认 base-url 是 DeepSeek
```

也可以用环境变量：`DB_URL` / `DB_USER` / `DB_PASSWORD` / `GITHUB_TOKEN` / `LLM_BASE_URL` / `LLM_API_KEY` / `LLM_MODEL`。

### 3. 起后端（8089）

```bash
cd repo-radar-server
mvn spring-boot:run
```

- 健康检查：<http://127.0.0.1:8089/api/health>，`db` 为 `UP` 即连通
- 接口文档：<http://127.0.0.1:8089/doc.html>

### 4. 起前端（5174，`/api` 已代理到 8089）

```bash
cd repo-radar-web
npm install
npm run dev
```

打开 <http://localhost:5174> 。没有数据时先去 `/admin` 点一次「跑今天的整链」，或直接调 `POST /api/pipeline/run`。

## 目录结构

```
repo-radar/
├── docs/                       每个模块一份实现文档 + 每次改造一份变更记录
│   └── images/                 README 用的页面截图
├── sql/                        建表脚本，按版本号递增
├── repo-radar-server/          Spring Boot 3 · Java 17
│   └── src/main/java/com/reporadar/
│       ├── client/github/      GitHub 只读客户端（分页、重试、超时）
│       ├── common/             统一返回、错误码、全局异常、健康检查
│       ├── config/             业务配置、LLM、线程池、本地缓存
│       └── modules/
│           ├── collect/        01 采集（三档配额 + 每日快照）
│           ├── clean/          02 清洗去重
│           ├── score/          03 评分（rule 包内一个维度一个类）
│           ├── issuecase/      04 排障证据与案例
│           ├── article/        05 项目卡（Writer + Critic）
│           ├── feed/           刊期与推文流接口（读者侧）
│           ├── admin/          06 审核后台接口
│           ├── feedback/       反馈闭环（标记、已读、书架数据源）
│           ├── shelf/          我的书架视图
│           └── pipeline/       一键出刊整链编排
└── repo-radar-web/             Vue 3 · Vite 6
    └── src/views/              FeedView / ScoreView / RepoDetailView / ShelfView / AdminView
```

## 文档

实现文档按模块排，改造记录按时间追加，都在 `docs/`：

| 阶段 | 文档 |
| --- | --- |
| 约定 | `00-Git分支与提交流程` · `01-项目约定` · `02-需求与整体设计` · `03-模块划分与开发顺序` · `04-接口文档规范` |
| 模块 | `05-M1 采集` · `06-M2 清洗去重` · `07-M3 评分筛选` · `08-M5 排障分析` · `09-M4 项目卡` · `10-M6 推文流` · `11-M8 审核后台` · `12-M7 反馈闭环` |
| 迭代 | `13-历史入选榜` · `14-一键出刊与整链定时` · `15-我的书架` · `16-项目头像` · `17-站内确认弹窗` · `18-书架与后台放宽` · `19-榜单折线` · `20~23-配色统一` · `24-读过自动判定` · `25-书架多标记聚合` · `26-7 日增量基线` · `27-首页低分卡与折线占位` · `28-编号统一与V6回填` · `29-整链步骤顺序号` · `30-卡片速读` |

---

<div align="center">
**Read the issues, not the stars.**

如果这个项目对你有帮助，欢迎 star ⭐

</div>
