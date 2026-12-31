package com.reporadar.modules.pipeline.job;

import com.reporadar.modules.pipeline.service.PipelineService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 每日整链定时任务（M1→M2→M3→M5→M4→M8 发布）。
 * <p>
 * 它和 {@code CollectJob} 是<b>互斥</b>的两个 bean，靠同一个开关 {@code radar.pipeline.chain-enabled} 二选一：
 * <ul>
 *   <li>开关 true（默认）→ 本类注册，CollectJob 不注册，每天 7 点跑整链；</li>
 *   <li>开关 false → 本类不注册，CollectJob 注册，每天 7 点只跑 M1，即改造前的老节奏。</li>
 * </ul>
 * 用一个开关而不是"两个任务都注册、各判一次"：两个 @Scheduled 同时命中同一个 cron，
 * 会在同一秒里采集两遍，日志和候选都会重，排查起来极难——互斥注册从结构上就没有这种可能。
 * <p>
 * 定时跑和手动跑走的是同一个 {@code PipelineService.run()}，"定时能跑手动过不了"这种事不会发生。
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "radar.pipeline.chain-enabled", havingValue = "true", matchIfMissing = true)
public class PipelineJob {

    private final PipelineService pipelineService;

    @Scheduled(cron = "${radar.pipeline.cron}")
    public void dailyChain() {
        try {
            pipelineService.run(null, false, "SCHEDULED");
        } catch (Exception e) {
            // 定时任务必须自己兜住异常：抛出去只会让这一个 tick 静默失败，还看不出断在哪
            log.error("每日整链任务执行失败", e);
        }
    }
}
