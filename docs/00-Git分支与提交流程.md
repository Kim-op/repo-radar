# Git 分支与提交流程（公司式 Git Flow 练习版）

> 目标：把"公司里怎么提代码"这套流程在一个真仓库里跑起来——
> **feature → PR → dev → release → 打 tag / 发 Release → main，线上出问题走 hotfix**。
> 本文既记录当前仓库的真实分支状态，也给出每一步对应的命令（本地）与 API（本机没网直连 GitHub 时用）。

---

## §1 分支模型

```text
main           ●──────────────●──────────────●        只放"已发布"的版本，每次进来都打 tag
                ╲            ╱ ╲            ╱
release/0.5.0    ●──●──●────●                        从 dev 切出，只接受 bugfix，冻结功能
                  ╱        ╲
dev        ●──●──●───────────●───────────●            集成线：所有 feature 汇入，必须能编译
            ╲      ╱ ╲          ╱
feature/*    ●──●─●   ●──●────●                      一个模块/一个需求一条，允许半成品
                              ╲
hotfix/*                        ●──●                 线上 bug 从 main 切出，修完同时回合 main 和 dev
```

| 分支 | 谁能进 | 纪律 |
| --- | --- | --- |
| `main` | 只接受来自 `release/*` 或 `hotfix/*` 的合并 | 每条提交都要打 tag；不允许直接 commit |
| `dev` | 接受 `feature/*` 的 PR 合并 | 必须 `mvn -B -DskipTests compile` 通过 |
| `feature/*` | 自己随便提交 | 命名 `feature/mN-<slug>`，一个模块一条 |
| `release/*` | 只接受 `fix/*` 的 bugfix，禁止新功能 | 从这里往 main 合，并打 `vX.Y.Z` |
| `hotfix/*` | 从 `main` 切，修完回合 `main` + `dev` | 修完立刻发 patch 版本（`v0.5.1`） |

**为什么不直接用 trunk-based**：公司里带 release 分支的团队仍然很多（发版要冻结、要回归），
这套流程正好能练到"分支冻结、只收 bugfix、双回合"这些真实约束。

---

## §2 现在仓库里已经有什么（2026-12-31 实测）

### 远端（GitHub）

| 分支/标签 | 指向 | 含义 |
| --- | --- | --- |
| `main` | `202a1e1` | v0.5.1 热修已进主干（M5 历史欠账见 §7） |
| `dev` | `66ad116` | 集成分支（已回合 v0.5.1） |
| `feature/m5-issuecase` | `69b622a` | M5 作业分支 |
| `release/0.5.0` | `69b622a` | v0.5.0 的发布分支（已冻结） |
| `hotfix/0.5.1-github-timeout` | `202a1e1` | v0.5.1 热修分支（合完可删） |
| tag `v0.5.0` | `69b622a` | 已挂 [Release 0.5.0](https://github.com/Kim-op/repo-radar/releases/tag/v0.5.0) |
| tag `v0.5.1` | `202a1e1` | annotated，已挂 [Release 0.5.1](https://github.com/Kim-op/repo-radar/releases/tag/v0.5.1) |

### 本地

`main` / `dev` / `feature/m5-issuecase` / `release/0.5.0` 四条都指向 `9c00d04`，
`hotfix/0.5.1-github-timeout` 指向 `c7cf2e8`（那一版超时修复），
annotated tag 两个：`v0.5.0`（`180f307`，指向 `9c00d04`）、`v0.5.1`（`0ed0e80`，指向 `c7cf2e8`）。当前在 `dev`。

本地与远端 sha 不同是正常的：远端历史由 API 逐次重建（父提交取远端最新 sha），本地是原始线性链。
**内容一致即可，别 fetch/merge/rebase。**

---

## §3 一个版本从开工到发版（完整六步）

### ① 开工：从 dev 切 feature

```powershell
git switch dev
git switch -c feature/m6-feed
```

### ② 写码 + 小步提交

```powershell
git add repo-radar-server/src/main/java/com/reporadar/modules/feed
git commit -m "feat(feed): FeedMapper 7 个只读 SQL + 三 VO"
git add repo-radar-web/src/views/FeedView.vue
git commit -m "feat(web): 今日观察列表页"
```

一条提交只做一件事，这样 review 的时候能一条条看，出问题能一条条 revert。

### ③ 推到远端 feature 分支（本机走 API，见 §4）

```text
GET   /commits/feature%2Fm6-feed          → 拿远端该分支 sha（没有就先 POST /git/refs 建）
POST  /git/trees   {base_tree, tree}      → 只放本次改动的文件
POST  /git/commits {message, tree, parents:[远端 sha]}
PATCH /git/refs/heads/feature%2Fm6-feed   → 指到新 commit
```

### ④ 开 PR：feature → dev

公司里这一步是**评审**，不是形式。PR 描述按这个模板写：

```markdown
## 做了什么
一句话。

## 怎么验证的
- [x] mvn compile 通过
- [x] 8091 启动，`GET /api/feed/dates` 返回 ["2026-12-30"]
- [x] 浏览器 5176 打开 /#/ ，10 行卡片正常，hover 放大生效

## 风险 / 影响面
只新增模块，未改动 M1~M5 任何文件。

## 截图
（贴详情页和列表页各一张）
```

单人项目也可以真开 PR：它的价值不在"等别人 approve"，而在**强制自己写验证清单**、
并且留下"这次改了什么、当时怎么验的"的记录。

### ⑤ 发版：dev → release/0.6.0 → 冻结 → 合 main → 打 tag

```text
① 从 dev 切发布分支（此刻功能冻死）
   git switch -c release/0.6.0 dev

② 只修 bug，不再加功能；每条修复也走 fix/* 小分支
   git switch -c fix/feed-hover jitter
   ...

③ 回归通过 → 合进 main → 打 tag → 建 Release
   POST /repos/.../merges  {base:"main", head:"release/0.6.0", commit_message:"release: v0.6.0"}
   POST /git/refs          {ref:"refs/tags/v0.6.0", sha:<main 新 sha>}
   POST /releases          {tag_name:"v0.6.0", name:"v0.6.0 — M6 推文流", body:<发版说明>}

④ 把 release 分支的修复回合到 dev（否则 dev 上下次又踩同样的坑）
   POST /repos/.../merges  {base:"dev", head:"release/0.6.0"}
```

### ⑥ 线上出 bug：hotfix（已在 v0.5.1 真跑一遍）

**起点必须是 main 或 tag，不能从 dev 切** —— dev 上可能已经有下个版本的功能，
热修要的是"当前线上那版 + 一个补丁"。

```powershell
# ① 从 tag 切，保证基线就是发布出去的那版
git switch -c hotfix/0.5.1-github-timeout v0.5.0

# ② 改 + 真跑验证 + 提交（只提交这一个文件，理由见下面的坑 3.1）
git add repo-radar-server/src/main/resources/application.yml
git commit -F msg.txt -- repo-radar-server/src/main/resources/application.yml

# ③ 合 main → patch 版 tag → 建 Release → 回合 dev
POST  /repos/.../merges   {base:"main", head:"hotfix/0.5.1-github-timeout"}
POST  /git/tags           {tag:"v0.5.1", object:<main 新 sha>, type:"commit"}   # 注释标签
POST  /git/refs           {ref:"refs/tags/v0.5.1", sha:<tag 对象 sha>}
POST  /releases           {tag_name:"v0.5.1", name:"v0.5.1 — …", body:<热修说明>}
POST  /repos/.../merges   {base:"dev", head:"main"}                            # 双回合
```

**hotfix 必须双回合**：只合 main 不合 dev，下个版本一发布 bug 就复活；只合 dev 不合 main，线上继续错。

#### v0.5.1 演练记录（2026-12-31，真跑）

| 环节 | 结果 |
| --- | --- |
| 修的是什么 | `radar.github.timeout` 默认 10s → 30s（不带 `application-local.yml` 的环境跑 M5 会 `SocketTimeout`） |
| 本地提交 | `c7cf2e8`（1 个文件，+6 −3） |
| 编译 | 干净 worktree（`--detach v0.5.0`）+ `mvn -DskipTests compile` → BUILD SUCCESS |
| 启动 | 8092 端口 `spring-boot:run` → `Started … in 4.941s` |
| 接口 | `/api/health` → `{"code":0,"data":{"db":"UP"}}`；`/api/issuecase/cases?date=2026-12-30` → 200 / 64854 字节 |
| 远端 | `main`=`202a1e1`、`dev`=`66ad116`、tag `v0.5.1`=`202a1e1`、[Release](https://github.com/Kim-op/repo-radar/releases/tag/v0.5.1) |

#### 坑 3.1：IDE 会偷偷把新文件塞进暂存区

IntelliJ 默认对"新建文件"自动 `git add`。你正在手敲 M4，新建的 `WriterArticle.java`、
`CriticVerdict.java` 这类空壳会被自动 staged，于是你以为只 `git add` 了一个 yml，
`git commit` 却把半个 M4 一起提交进去了（本次真踩到两次，靠 `git reset --soft HEAD~1` 撤回）。

两条防御，任选：

```powershell
# 方案一（推荐）：提交前必看暂存区，和自己想提交的对一遍
git diff --cached --name-only

# 方案二：用 pathspec 精确提交，只提交点名文件，其余留在暂存区不动
git commit -F msg.txt -- repo-radar-server/src/main/resources/application.yml
```

#### 坑 3.2：推远端时内容要从 commit 里取，不能从工作区读

脚本读工作区的 `application.yml` 去建 blob，但这个文件已经被 `git switch dev` 还原成
旧内容（10s），于是新 tree 的 sha 与 base 完全相同 —— 推上去的是一个**空提交**：
tag 打了、Release 也建了，但里面没有任何改动。教训是：

```powershell
# 取"提交里的内容"，不是"目录里的内容"
git show c7cf2e8:repo-radar-server/src/main/resources/application.yml > .\tmp.yml

# 建完 tree 立刻自检：sha 与 base_tree 相同 = 一个字都没改，立刻停下
if ($newTree -eq $baseTree) { throw 'tree unchanged' }
```

空提交那轮产生的 `6a83404` / merge `74f02ad` / tag / Release 全部按"删 Release →
删 tag ref → 建正确 commit → `PATCH refs/heads/main` 强制指过去 →
`PATCH refs/heads/dev` 退回 `69b622a` 再重新合并"清理掉，最终落到 `202a1e1`。
刚创建、没人拉过的公共对象可以这样重做；换成别人已经 clone 过的分支就得用 revert 而不是改写。

---

## §4 本机怎么推（`git push` 不可用时的固定套路）

`github.com:443` 直连超时（HEAD 请求 21 秒失败），`api.github.com` 正常（1 秒）。
所以所有远端写操作都走 Git Data API：

```text
1. GET   /repos/{o}/{r}/commits/{branch}     → 拿该分支当前 sha + 它的 tree
2. POST  /git/trees  { base_tree, tree }     → 本次改动文件（内容内联，UTF-8 字符串）
3. POST  /git/commits{ message, tree, parents:[当前 sha] }
4. PATCH /git/refs/heads/{branch}            → 指到新 commit
```

三个坑（都真踩过）：

- **父提交必须用远端 sha**，不能用本地 `HEAD~1`，否则远端出现"父提交不存在"的悬空提交
- `POST /git/commits` 偶发 `The response ended prematurely` —— **tree 已经建好了，重试只重试 commit + ref**，不要重复建 tree
- 中文路径/内容要按 UTF-8 字节提交，否则文档名和正文会乱码

参考脚本：`C:\Users\Cammy\AppData\Local\Temp\push_m5_api.ps1`（按模块改文件清单即可复用）。

---

## §5 合并、删除分支（都用 API）

```text
# 合并（会生成 merge commit；快进时返回 204 且没有新 commit）
POST /repos/{o}/{r}/merges  { "base": "dev", "head": "feature/m6-feed", "commit_message": "merge: M6 合入 dev" }

# 删分支（合完就删，公司里通常也这么做，避免分支列表腐烂）
DELETE /repos/{o}/{r}/git/refs/heads/feature%2Fm6-feed
```

分支名里的 `/` 在 URL 里要写成 `%2F`，否则 404——这是最容易莫名其妙失败的一处。

---

## §6 版本号与 tag 规则

用语义化版本 `MAJOR.MINOR.PATCH`，结合模块进度：

| 场景 | 版本 | 例子 |
| --- | --- | --- |
| 新增一个模块（功能） | MINOR +1 | v0.5.0（M1~M5）、v0.6.0（+M6） |
| 修线上 bug | PATCH +1 | v0.6.1 |
| 重构/架构变化（本项目暂时不会） | MAJOR +1 | v1.0.0 等八个模块齐了再说 |

tag 一律 `v` 前缀，跟 Release 页面一一对应。**不要打无说明的裸 tag**——
Release 里的说明写清"这个版本多了什么、怎么验的、有什么已知限制"，
三个月后回来看它比看代码快。

---

## §7 M5 的历史欠账

理想拓扑里 `main` 应该只到 M4（`07261f0`），M5 停在 `dev` / `release/0.5.0`。
现在是三条分支都指向 M5，因为 M5 是先直接推上 `main` 的，之后才切分支。

要清理就一条（**改写公开分支历史，等你点头**）：

```text
PATCH /git/refs/heads/main  { "sha": "07261f0d5566b7c4c178cd45dec1cf8fc65839a4", "force": true }
```

不清也能继续：从 M6 起按 §3 走，`dev` 自然领先 `main`，`main` 只在发版时前进。

---

## §8 分支保护（想更接近公司就开）

刚试过用 API 开保护，返回 `403 Resource not accessible by personal access token`——
令牌没有 Administration 写权限。要在网页上手动开：

```text
仓库 → Settings → Branches → Add branch ruleset（或 Add rule）
  目标分支：main
  ✅ Require a pull request before merging
  ✅ Require status checks to pass（如果以后接 CI）
  ❌ Allow force pushes（关掉，历史不可改写）
```

`dev` 建议只开"禁止 force push"，不强求 PR——不然一个人开发会烦。

---

## §9 提交信息格式

```text
<type>(<scope>): <一句话说清做了什么>

- 为什么这么做（不是复述代码）
- 踩到的坑 / 做了哪些取舍
```

`type`：`feat` / `fix` / `docs` / `refactor` / `test` / `chore`
`scope`：`collect` / `clean` / `score` / `issuecase` / `article` / `feed` / `admin` / `feedback` / `config`，或 `web` / `docs` / `ci`

只改配置、不碰 Java 的提交用 `fix(config):` 或 `chore(config):`，一看 `scope` 就知道影响面。

示例（M8 那两个真实 bug 的提交长这样）：

```text
fix(admin): 重生成后把审核状态打回 PENDING，并还原 item_order

- M4 的 generate 是覆盖更新同一行，不动 review_status；不打回会出现
  "后台显示已通过、正文已是新内容"，等于没审就发布
- 单仓模式下 M4 内部 order 恒为 1，会与真正的第 1 位撞号，
  重生成后用原值 updateItemOrder 还原
```

---

## §10 常用命令备忘

```powershell
git branch -vv                              # 本地分支 + 跟踪状态
git switch -c feature/m6-feed dev           # 从 dev 切 feature
git switch -c release/0.6.0 dev             # 从 dev 切发布分支
git switch -c hotfix/x v0.6.0               # 从 tag 切 hotfix
git log --oneline --graph --all -15         # 看拓扑
git tag -a v0.5.0 -m "M1~M5"                # 本地打 annotated tag
git branch -d feature/m5-issuecase          # 合完删本地分支（-D 强删）
```

远端侧：建分支/标签 `POST /git/refs`，删分支 `DELETE /git/refs/heads/<name>`，
合并 `POST /merges`，发版 `POST /releases`。
