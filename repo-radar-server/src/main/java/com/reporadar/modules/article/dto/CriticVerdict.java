package com.reporadar.modules.article.dto;

import lombok.Data;

import java.util.List;

/**
 * Critic（复核模型）的判定结果。
 * <p>
 * Critic 不重写卡片，只回答三个问题：
 * 1）有没有证据支持（防幻觉）；2）有没有夸大/编造功能；3）字段是否完整、等级是否合理。
 * 不通过时必须给出 rejectReason（以及逐条 issues），Writer 才知道怎么改。
 */
@Data
public class CriticVerdict {

    /** true=通过（APPROVED）；false=打回（REJECTED，或带意见让 Writer 重写一轮） */
    private Boolean approved;

    /** 0~100 的质量分，可选，只用于日志和后台展示，不参与发布判断 */
    private Integer score;

    /** 逐条问题，如"亮点第 2 条'支持分布式'在证据中没有依据" */
    private List<String> issues;

    /** 打回原因的一句话总结，最终落 rr_repo_article.reject_reason */
    private String rejectReason;
}