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
import com.reporadar.modules.pipeline.vo.PipelineRunVO;
import com.reporadar.modules.pipeline.vo.PipelineStepVO;
import com.reporadar.modules.score.service.ScoreService;
import com.reporadar.modules.score.vo.ScoreResultVO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 整链编排的行为约束。
 * <p>
 * 只测编排自己的逻辑（顺序、失败即停、跳过、防重入），<b>不测</b>各模块的业务：
 * 那六步的业务各有自己的单测（CollectQueryPlannerTest / CleanRuleTest / ScoreRuleTest / ...），
 * 这里再用 Mock 复刻一遍就是重复劳动，还会让"改 DTO 字段就要改两处测试"。
 */
@ExtendWith(MockitoExtension.class)
class PipelineServiceImplTest {

    @Mock CollectService collectService;
    @Mock CleanService cleanService;
    @Mock ScoreService scoreService;
    @Mock IssueCaseService issueCaseService;
    @Mock ArticleService articleService;
    @Mock AdminService adminService;

    private final LocalDate day = LocalDate.of(2026, 12, 31);

    private PipelineServiceImpl service(RadarProperties props) {
        return new PipelineServiceImpl(props, collectService, cleanService, scoreService,
                issueCaseService, articleService, adminService);
    }

    private RadarProperties props() {
        return new RadarProperties();
    }

    private void stubHappyPath(boolean withPublish) {
        CollectResultVO c = new CollectResultVO();
        c.setFetchedCount(47);
        c.setCandidateCreated(28);
        c.setRepoCreated(20);
        when(collectService.collectToday()).thenReturn(c);

        CleanResultVO cl = new CleanResultVO();
        cl.setTotal(78);
        cl.setPassed(60);
        cl.setRejected(18);
        when(cleanService.clean(any())).thenReturn(cl);

        ScoreResultVO sc = new ScoreResultVO();
        sc.setCandidateCount(60);
        sc.setSelectedCount(10);
        when(scoreService.score(any())).thenReturn(sc);

        FetchResultVO fc = new FetchResultVO();
        fc.setRepoCount(10);
        fc.setIssueCount(300);
        fc.setPrCount(200);
        fc.setCaseCount(30);
        when(issueCaseService.fetch(any())).thenReturn(fc);

        GenerateResultVO g = new GenerateResultVO();
        g.setDailyIssueId(2L);
        g.setItemCount(10);
        g.setArticleCount(10);
        g.setApprovedCount(9);
        g.setRejectedCount(1);
        when(articleService.generate(any(), anyBoolean(), isNull())).thenReturn(g);

        // 刊期真实状态一律查库：M4 返回的"通过数"在 force=false 跳过已有卡时是 0，
        // 但库里明明有 9 张 APPROVED —— 曾经就是因为信了 M4 的返回值，导致整链跑完不发布
        AdminIssueDetailVO d = new AdminIssueDetailVO();
        d.setId(2L);
        d.setPublishStatus("DRAFT");
        d.setApprovedCount(9);
        d.setPublishable(true);
        when(adminService.issueDetail(2L)).thenReturn(d);

        if (withPublish) {
            AdminIssueDetailVO published = new AdminIssueDetailVO();
            published.setId(2L);
            published.setPublishStatus("PUBLISHED");
            published.setApprovedCount(9);
            when(adminService.publish(2L)).thenReturn(published);
        }
    }

    @Test
    @DisplayName("六步都成：顺序固定 M1→M2→M3→M5→M4→M8，状态 SUCCESS")
    void happyPath() {
        stubHappyPath(true);
        PipelineRunVO run = service(props()).run(day, false, "MANUAL");

        assertThat(run.getStatus()).isEqualTo("SUCCESS");
        assertThat(run.getSteps()).extracting(PipelineStepVO::getStage)
                .containsExactly("M1", "M2", "M3", "M5", "M4", "M8");
        assertThat(run.getSteps()).allMatch(s -> "SUCCESS".equals(s.getStatus()));
        // 汇总字段要回填：前端靠这三个数直接画结论，不再回头请求各模块接口
        assertThat(run.getSelectedCount()).isEqualTo(10);
        assertThat(run.getApprovedCount()).isEqualTo(9);
        assertThat(run.getPublishStatus()).isEqualTo("PUBLISHED");
        assertThat(run.getCostMs()).isGreaterThanOrEqualTo(0);
        assertThat(run.getEndTime()).isNotBlank();
    }

    @Test
    @DisplayName("M3 入选 0 条：不再往下空跑，M5/M4/M8 全部 SKIPPED，整体 PARTIAL")
    void zeroSelectedStopsRest() {
        CollectResultVO c = new CollectResultVO();
        when(collectService.collectToday()).thenReturn(c);
        CleanResultVO cl = new CleanResultVO();
        when(cleanService.clean(any())).thenReturn(cl);
        ScoreResultVO sc = new ScoreResultVO();
        sc.setCandidateCount(60);
        sc.setSelectedCount(0);
        when(scoreService.score(any())).thenReturn(sc);

        PipelineRunVO run = service(props()).run(day, false, "SCHEDULED");

        assertThat(run.getStatus()).isEqualTo("PARTIAL");
        assertThat(run.getSteps()).extracting(PipelineStepVO::getStatus)
                .containsExactly("SUCCESS", "SUCCESS", "SKIPPED", "SKIPPED", "SKIPPED", "SKIPPED");
        // 关键：0 入选时绝不能去拉 GitHub 配额和烧 token
        verify(issueCaseService, never()).fetch(any());
        verify(articleService, never()).generate(any(), anyBoolean(), isNull());
    }

    @Test
    @DisplayName("M4 抛异常：失败即停，M8 记 SKIPPED，整体 FAILED 并带出原因")
    void articleFailureFailsFast() {
        CollectResultVO c = new CollectResultVO();
        when(collectService.collectToday()).thenReturn(c);
        CleanResultVO cl = new CleanResultVO();
        when(cleanService.clean(any())).thenReturn(cl);
        ScoreResultVO sc = new ScoreResultVO();
        sc.setSelectedCount(10);
        when(scoreService.score(any())).thenReturn(sc);
        FetchResultVO fc = new FetchResultVO();
        when(issueCaseService.fetch(any())).thenReturn(fc);
        when(articleService.generate(any(), anyBoolean(), isNull()))
                .thenThrow(new IllegalStateException("writer 调用超时"));

        PipelineRunVO run = service(props()).run(day, false, "MANUAL");

        assertThat(run.getStatus()).isEqualTo("FAILED");
        assertThat(run.getSteps().get(4).getStatus()).isEqualTo("FAILED");
        assertThat(run.getSteps().get(4).getDetail()).contains("writer 调用超时");
        assertThat(run.getSteps().get(5).getStatus()).isEqualTo("SKIPPED");
        assertThat(run.getMessage()).contains("M4");
        // 失败时绝不能发布：宁可没有刊期，也不要发出一期残缺的
        verify(adminService, never()).publish(any());
        // 但前面几步的成果必须留着（每步自己落库，编排不包大事务）
        verify(scoreService).score(day);
    }

    @Test
    @DisplayName("本期已经发布过：M8 记成功但不重发，整天补跑一次不会被判失败")
    void alreadyPublishedIsNoopSuccess() {
        stubHappyPath(false);
        AdminIssueDetailVO published = new AdminIssueDetailVO();
        published.setId(2L);
        published.setPublishStatus("PUBLISHED");
        published.setApprovedCount(9);
        published.setPublishable(false); // M8 已发布时的真实返回值就是不可再发
        when(adminService.issueDetail(2L)).thenReturn(published);

        PipelineRunVO run = service(props()).run(day, false, "MANUAL");

        assertThat(run.getStatus()).isEqualTo("SUCCESS");
        assertThat(run.getSteps().get(5).getStatus()).isEqualTo("SUCCESS");
        assertThat(run.getSteps().get(5).getDetail()).contains("已是 PUBLISHED");
        assertThat(run.getPublishStatus()).isEqualTo("PUBLISHED");
        assertThat(run.getApprovedCount()).isEqualTo(9);
        verify(adminService, never()).publish(any());
    }

    @Test
    @DisplayName("关掉自动发布：M8 跳过，整体 PARTIAL，刊期仍在草稿")
    void autoPublishOff() {
        RadarProperties props = props();
        props.getPipeline().setChainAutoPublish(false);
        stubHappyPath(false);

        PipelineRunVO run = service(props).run(day, false, "MANUAL");

        assertThat(run.getStatus()).isEqualTo("PARTIAL");
        assertThat(run.getSteps().get(5).getStatus()).isEqualTo("SKIPPED");
        assertThat(run.getSteps().get(5).getDetail()).contains("chain-auto-publish");
        verify(adminService, never()).publish(any());
    }

    @Test
    @DisplayName("上一次没跑完就再点：直接回 BUSY，不会并发跑第二遍")
    void refusesConcurrentRun() throws Exception {
        CountDownLatch gate = new CountDownLatch(1);
        when(collectService.collectToday()).thenAnswer(inv -> {
            gate.await(5, TimeUnit.SECONDS);
            return new CollectResultVO();
        });
        PipelineServiceImpl impl = service(props());

        AtomicReference<PipelineRunVO> first = new AtomicReference<>();
        Thread worker = new Thread(() -> first.set(impl.run(day, false, "MANUAL")));
        worker.start();
        // 等它真的进入 M1（collectToday 被调用了）再发第二次请求，否则可能还没 compareAndSet
        Thread.sleep(300);
        PipelineRunVO second = impl.run(day, false, "MANUAL");

        assertThat(second.getStatus()).isEqualTo("BUSY");
        assertThat(second.getSteps()).isEmpty();
        assertThat(impl.isRunning()).isTrue();

        gate.countDown();
        worker.join(5000);
        assertThat(first.get().getStatus()).isNotEqualTo("BUSY");
        // 跑完必须把"运行中"标志放掉，否则这个进程再也没法触发第二次
        assertThat(impl.isRunning()).isFalse();
    }
}
