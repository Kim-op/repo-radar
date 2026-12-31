package com.reporadar.modules.score.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 每日评分趋势的一行（首页仪表盘柱状图用）。
 * <p>
 * 数据全部来自 rr_repo_score，不新建表：
 * 每一天的"入选数"和"入选均分"都是评分表的聚合结果，属于可以随时重算的读模型，
 * 没必要为它再落一张表（和 V3 统计表的区别：V3 是"按仓库"的累计，这个是"按日期"的聚合）。
 */
@Data
public class DailyTrendVO {

    /** 评分日期 */
    private LocalDate date;

    /** 当日参与评分的仓库数（候选数） */
    private Integer scoredCount;

    /** 当日入选数（selected=1 的条数，正常就是配置的 select-count） */
    private Integer selectedCount;

    /** 当日入选仓库的平均总分，保留两位；没有入选时为 null */
    private BigDecimal avgTotal;
}
