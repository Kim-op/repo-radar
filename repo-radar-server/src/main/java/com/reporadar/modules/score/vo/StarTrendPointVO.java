package com.reporadar.modules.score.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;

/**
 * 榜单行里那条迷你星标折线上的一个点。
 * <p>
 * 为什么在 score 模块里重新定义一份、而不是直接 import feed 模块的 StarPointVO：
 * M3 是上游、M6 是下游，让"评分"反过来依赖"日报"的 VO，模块方向就倒过来了，
 * 以后 feed 调整字段会莫名其妙地影响榜单接口。两个类的形状一样是有意的——
 * 它本来就是同一张快照表的同一组列，字段口径以 {@code rr_repo_daily_snapshot} 为准。
 * <p>
 * 只带三列：日期定位横轴、星数定位纵轴、当日增量给悬浮提示用；
 * fork / issue 的历史不进这条线。
 */
@Data
@Schema(description = "星标趋势点")
public class StarTrendPointVO {

    @Schema(description = "快照日期")
    private LocalDate date;

    @Schema(description = "当日 star 数")
    private Integer starCount;

    @Schema(description = "相对前一天快照的增量；没有前一天快照时为 0")
    private Integer increment1d;

    public StarTrendPointVO() {
    }

    public StarTrendPointVO(LocalDate date, Integer starCount, Integer increment1d) {
        this.date = date;
        this.starCount = starCount;
        this.increment1d = increment1d;
    }
}
