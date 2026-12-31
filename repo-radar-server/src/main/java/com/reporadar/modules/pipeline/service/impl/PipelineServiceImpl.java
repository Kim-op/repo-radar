package com.reporadar.modules.pipeline.service.impl;

import com.reporadar.config.RadarProperties;
import com.reporadar.modules.admin.service.AdminService;
import com.reporadar.modules.admin.vo.AdminIssueDetailVO;
import com.reporadar.modules.article.service.ArticleService;
import com.reporadar.modules.article.vo.GenerateResultVO;
import com.reporadar.modules.clean.service.CleanService;
import com.reporadar.modules.clean.vo.CleanResultVO;
import com.reporadar.modules.collect.service.CollectService;
import com.reporadar.modules.collect.vo.CollectResultVO;
import com.reporadar.modules.issuecase.service.IssueCaseService;
import com.reporadar.modules.issuecase.vo.FetchResultVO;
import com.reporadar.modules.pipeline.service.PipelineService;
import com.reporadar.modules.pipeline.vo.PipelineRunVO;
import com.reporadar.modules.pipeline.vo.PipelineStepVO;
import com.reporadar.modules.score.service.ScoreService;
import com.reporadar.modules.score.vo.ScoreResultVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 整链编排实现。
 * <p>
 * 三条设计红线（都是"出事时能救"的角度）：
 * <ol>
 *   <li><b>每步自己落库，编排不包事务</b>：整链没有总事务，M2 成功了 M3 挂了，M2 的结果仍然有效，
 *       重跑只会幂等覆盖。要是包一个大事务，最后一步失败会把前面几分钟的成果一起回滚——那才是灾难。</li>
 *   <li><b>失败即停</b>：某一步抛异常就停，后面的步骤记 SKIPPED。理由很实际：M3 没选出仓库，
 *       后面 M5/M4 去跑就是空跑，还会白吃 GitHub 配额和 LLM token。</li>
 *   <li><b>同一时间只允许一个整链</b>：单实例用 AtomicBoolean 挡住重复点击。
 *       没上分布式锁是刻意的：这个项目单实例部署，多实例时该换的是调度器（XXL-JOB 自带防重），
 *       而不是在这里加一把半对的锁。</li>
 * </ol>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PipelineServiceImpl implements PipelineService {

    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /** 步骤签名：返回一句话结果；想主动跳过就抛 SkipStep */
    @FunctionalInterface
    private interface StepAction {
        String run();
    }

    /** 主动跳过（不算失败，也不打断后续步骤），比如"自动发布关掉了""0 张通过卡发不出去" */
    private static class SkipStep extends RuntimeException {
        SkipStep(String message) {
            super(message);
        }
    }

    /**
     * 这一步没过，但<b>整链没有必要继续</b>：后面的步骤全部记 SKIPPED，整体记 PARTIAL。
     * <p>
     * 和 {@link SkipStep} 的区别很关键：SkipStep 是"这一步不干、下一步照常"（比如不发布但已经跑完），
     * AbortStep 是"前置条件不成立、后面别跑了"（比如 M3 一条都没选出来，再去拉 M5 的 GitHub 配额
     * 和 M4 的 token 就是纯浪费）。两者都不算 FAILED —— 业务上没有出故障，只是不需要继续。
     */
    private static class AbortStep extends RuntimeException {
        AbortStep(String message) {
            super(message);
        }
    }

    /** 一步的定义：模块号 + 中文名 + 动作 */
    private record StepDef(String stage, String name, StepAction action) {
    }

    private final RadarProperties props;
    private final CollectService collectService;
    private final CleanService cleanService;
    private final ScoreService scoreService;
    private final IssueCaseService issueCaseService;
    private final ArticleService articleService;
    private final AdminService adminService;

    /** 用 AtomicBoolean 而不是 synchronized：compareAndSet 能"试着拿锁"，拿不到就直接回 BUSY，不阻塞请求线程 */
    private final AtomicBoolean running = new AtomicBoolean(false);

    /** 最近一次运行的快照，只存内存，重启即失效 */
    private volatile PipelineRunVO last;

    @Override
    public PipelineRunVO run(LocalDate date, boolean forceArticle, String trigger) {
        LocalDate target = date == null ? LocalDate.now() : date;
        if (!running.compareAndSet(false, true)) {
            // 明确告诉调用方"不是失败，是还在跑"，前端才能显示"运行中"而不是报错
            PipelineRunVO busy = new PipelineRunVO();
            busy.setDate(target);
            busy.setStatus("BUSY");
            busy.setTrigger(trigger);
            busy.setMessage("上一次整链还在跑，等它跑完再点（同时跑两遍会让 M3 入选、M4 生成互相打架）");
            return busy;
        }

        PipelineRunVO vo = new PipelineRunVO();
        // 步骤列表用 CopyOnWriteArrayList：一边跑一边被别人读（前端轮询 /status 时 Jackson 正在遍历它），
        // 普通 ArrayList 在这种"边写边读"下会抛 ConcurrentModificationException。
        // 这个列表最多 6 个元素，写时复制的开销可以忽略
        vo.setSteps(new CopyOnWriteArrayList<>());
        vo.setRunId("pipe-" + target + "-" + System.currentTimeMillis());
        vo.setDate(target);
        vo.setTrigger(trigger);
        vo.setStartTime(LocalDateTime.now().format(TS));
        // 先把"进行中"的快照放出去：整链要跑几分钟，前端靠轮询 /status 看它一步步走过来。
        // vo 是同一个对象、边跑边填，所以轮询看到的是真进度，不是假装出来的进度条
        last = vo;
        long t0 = System.currentTimeMillis();

        // 顺序就是数据依赖顺序：候选 → 清洗 → 评分入选 → 排障证据 → 项目卡 → 发布
        List<StepDef> defs = List.of(
                new StepDef("M1", "采集候选", this::doCollect),
                new StepDef("M2", "清洗去重", () -> doClean(target)),
                new StepDef("M3", "评分入选", () -> doScore(target, vo)),
                new StepDef("M5", "排障证据", () -> doIssueCase(target)),
                new StepDef("M4", "项目卡生成", () -> doArticle(target, forceArticle, vo)),
                new StepDef("M8", "发布刊期", () -> doPublish(vo))
        );

        boolean failed = false;
        boolean aborted = false;
        try {
            for (StepDef def : defs) {
                if (failed || aborted) {
                    // 前面挂了/或者已经确定没必要往下跑：后面的步骤记 SKIPPED，不执行。
                    // 这样"断在哪"在时间线上是连续可读的
                    PipelineStepVO skipped = new PipelineStepVO();
                    skipped.setStage(def.stage());
                    skipped.setName(def.name());
                    skipped.setStatus("SKIPPED");
                    skipped.setDetail(aborted ? "前一步判定无需继续，本步未执行" : "前一步失败，本步未执行");
                    vo.getSteps().add(skipped);
                    continue;
                }
                PipelineStepVO step = new PipelineStepVO();
                step.setStage(def.stage());
                step.setName(def.name());
                step.setStatus("RUNNING");
                // 先挂上去再执行：整链动辄几分钟，前端轮询 /status 时至少要能看到"现在卡在哪一步"，
                // 而不是六行空白等到最后一起蹦出来
                vo.getSteps().add(step);
                long st = System.currentTimeMillis();
                try {
                    step.setDetail(def.action().run());
                    step.setStatus("SUCCESS");
                } catch (SkipStep e) {
                    step.setStatus("SKIPPED");
                    step.setDetail(e.getMessage());
                } catch (AbortStep e) {
                    step.setStatus("SKIPPED");
                    step.setDetail(e.getMessage());
                    vo.setMessage(e.getMessage());
                    aborted = true;
                } catch (Exception e) {
                    step.setStatus("FAILED");
                    step.setDetail(shortMsg(e));
                    vo.setMessage(def.stage() + " " + def.name() + " 失败：" + shortMsg(e));
                    log.error("整链步骤 {}-{} 失败", def.stage(), def.name(), e);
                    failed = true;
                } finally {
                    step.setCostMs(System.currentTimeMillis() - st);
                    log.info("整链 {} {}-{} => {} ({}) {}ms", vo.getRunId(), def.stage(), def.name(),
                            step.getStatus(), step.getDetail(), step.getCostMs());
                }
            }
        } finally {
            // 死锁兜底：万一抛的是 Error 或上面某行 NPE，也必须把"运行中"标志放掉，
            // 否则这个进程再也不可能触发第二次整链（只能重启）
            running.set(false);
        }

        vo.setCostMs(System.currentTimeMillis() - t0);
        vo.setEndTime(LocalDateTime.now().format(TS));
        vo.setStatus(failed ? "FAILED" : (hasSkipped(vo) ? "PARTIAL" : "SUCCESS"));
        if (vo.getMessage() == null && "PARTIAL".equals(vo.getStatus())) {
            vo.setMessage("跑完了，但有步骤被跳过（见时间线里的灰色步骤）");
        }
        last = vo;
        return vo;
    }

    @Override
    public PipelineRunVO lastRun() {
        return last;
    }

    @Override
    public boolean isRunning() {
        return running.get();
    }

    // ============ 六个步骤的具体动作：只负责调原模块并翻译成一句话 ============

    private String doCollect() {
        CollectResultVO r = collectService.collectToday();
        return "候选 " + r.getCandidateCreated() + " / 抓取 " + r.getFetchedCount()
                + " / 新仓库 " + r.getRepoCreated();
    }

    private String doClean(LocalDate date) {
        CleanResultVO r = cleanService.clean(date);
        return "总数 " + r.getTotal() + " / 通过 " + r.getPassed() + " / 拒 " + r.getRejected();
    }

    private String doScore(LocalDate date, PipelineRunVO vo) {
        ScoreResultVO r = scoreService.score(date);
        vo.setSelectedCount(r.getSelectedCount());
        if (r.getSelectedCount() <= 0) {
            // 一个都没选出来，后面 M5/M4 全是空跑，直接在这里断掉比"跑完发现是空的"省几分钟
            throw new AbortStep("今日入选 0 条（复核 M2 阈值或候选池），后续步骤不值得跑");
        }
        return "候选 " + r.getCandidateCount() + " / 入选 " + r.getSelectedCount();
    }

    private String doIssueCase(LocalDate date) {
        FetchResultVO r = issueCaseService.fetch(date);
        return "仓库 " + r.getRepoCount() + " / Issue " + r.getIssueCount()
                + " / PR " + r.getPrCount() + " / 案例 " + r.getCaseCount();
    }

    private String doArticle(LocalDate date, boolean force, PipelineRunVO vo) {
        GenerateResultVO r = articleService.generate(date, force, null);
        vo.setDailyIssueId(r.getDailyIssueId());
        // 这里不写 vo.approvedCount：M4 返回的"通过数"只是<b>本次新生成</b>里通过了几张，
        // 卡片已经存在时会全是 0。刊期到底有几张能发，必须以库里的状态为准（发布那一步去查）
        return "项目行 " + r.getItemCount() + " / 新生成 " + r.getArticleCount()
                + " / 跳过 " + r.getSkippedCount() + " / 驳回 " + r.getRejectedCount()
                + " / 失败 " + r.getFailedCount();
    }

    private String doPublish(PipelineRunVO vo) {
        if (vo.getDailyIssueId() == null) {
            throw new SkipStep("没有刊期（M4 没跑到），无法发布");
        }
        // 真相只有一个：库里这一期到底有几张 APPROVED。不信 M4 的返回值——
        // force=false 时 M4 会整段跳过已有卡片，返回值里的通过数是 0，但库里明明有 10 张
        AdminIssueDetailVO d = adminService.issueDetail(vo.getDailyIssueId());
        vo.setApprovedCount(d.getApprovedCount());
        vo.setPublishStatus(d.getPublishStatus());

        // 已经发布过就不动它：M8 的 publish 在"已发布"状态下会判为不可操作（提示要改内容先下架），
        // 整链再把这句话当失败就很冤——同一天重复跑一次整链是完全正常的操作（补跑、修数据后重跑）
        if ("PUBLISHED".equals(d.getPublishStatus())) {
            return "刊期 #" + d.getId() + " 已是 PUBLISHED（" + d.getApprovedCount() + " 张卡），无需重发";
        }
        if (!props.getPipeline().isChainAutoPublish()) {
            throw new SkipStep("chain-auto-publish=false，停在待审（库里已通过 " + d.getApprovedCount() + " 张）");
        }
        if (!d.isPublishable()) {
            // 0 张通过卡、或缺卡，M8 会拒绝。这里主动跳过并说清原因，别让整链报成 FAILED
            throw new SkipStep("刊期不可发布：" + d.getBlockReason() + "（去审核后台通过/重生成后再发）");
        }
        AdminIssueDetailVO p = adminService.publish(vo.getDailyIssueId());
        vo.setPublishStatus(p.getPublishStatus());
        // publish 幂等：本来就是 PUBLISHED 的再发一次也只是原样返回，所以这里不用先查状态
        return "刊期 #" + p.getId() + " → " + p.getPublishStatus() + "（" + p.getApprovedCount() + " 张卡）";
    }

    private boolean hasSkipped(PipelineRunVO vo) {
        List<PipelineStepVO> steps = vo.getSteps() == null ? new ArrayList<>() : vo.getSteps();
        return steps.stream().anyMatch(s -> "SKIPPED".equals(s.getStatus()));
    }

    /** 异常消息可能很长（带 SQL、带堆栈），时间线上只留前 200 字，完整堆栈在日志里 */
    private String shortMsg(Exception e) {
        String msg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        return msg.length() > 200 ? msg.substring(0, 200) + "…" : msg;
    }
}
