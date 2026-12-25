package com.reporadar.modules.collect.job;

import com.reporadar.modules.collect.service.CollectService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 每日采集定时任务。
 * <p>
 * 第一版用 Spring Scheduling，够用且零依赖；需要分布式调度（多实例只跑一次、可视化重跑、报警）
 * 时再换成 XXL-JOB，届时只需把这里的入口换成 XxlJob 注解，服务层不动。
 * <p>
 * cron 从配置读，改时间不用改代码。
 */
@Slf4j
@Component
@RequiredArgsConstructor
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