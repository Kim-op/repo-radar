package com.reporadar.modules.pipeline.service;

import com.reporadar.modules.pipeline.vo.PipelineRunVO;

import java.time.LocalDate;

/**
 * 整链编排（一键出刊）。
 * <p>
 * 它自己**不实现任何业务**，只负责"按顺序调、记状态、失败就停"。
 * 每一步仍然是原来那个模块的 service，接口没变——这样单跑某一步（比如只想重跑 M3）
 * 和整链跑用的是同一段代码，不存在"手动能过、整链过不了"的分叉。
 */
public interface PipelineService {

    /**
     * 跑一次整链。
     *
     * @param date 出刊日期，null 取今天
     * @param forceArticle 是否强制重新生成项目卡（覆盖已有卡，费 token）
     * @param trigger MANUAL / SCHEDULED，只用于记录，不影响行为
     */
    PipelineRunVO run(LocalDate date, boolean forceArticle, String trigger);

    /** 最近一次运行快照，没有则返回 null */
    PipelineRunVO lastRun();

    /** 当前是否有整链在跑 */
    boolean isRunning();
}
