package com.reporadar.modules.collect.job;

import com.reporadar.modules.collect.service.CollectService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 每日采集定时任务。
 * <p>
 * 第一版用 Spring Scheduling，够用且零依赖；需要分布式调度（多实例只跑一次、可视化重跑、报警）
 * 时再换成 XXL-JOB，届时只需把这里的入口换成 XxlJob 注解，服务层不动。
 * <p>
 * cron 从配置读，改时间不用改代码。
 * <p>
 * <b>2026-12-31 起它与 {@code PipelineJob} 互斥</b>：整链开关 {@code radar.pipeline.chain-enabled=true}
 * 时本 bean 不注册（整链自己会先跑 M1）；开关置 false 时本 bean 接管，行为与改造前完全一致。
 * 换句话说，这个类就是"一键出刊"的备份方案——想退回去，只改一行配置。
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "radar.pipeline.chain-enabled", havingValue = "false")
public class CollectJob {

    private final CollectService collectService;

    @Scheduled(cron = "${radar.pipeline.cron}")
    public void dailyCollect() {
        try {
            collectService.collectToday();
        } catch (Exception e) {
            // 定时任务里必须自己兜住异常，否则一次失败会让后续调度静默中断
            log.error("每日采集任务执行失败", e);
        }
    }
}