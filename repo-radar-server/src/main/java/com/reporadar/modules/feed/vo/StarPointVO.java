package com.reporadar.modules.feed.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;

/**
 * 星标趋势上的一个点（某一天该仓库有多少 star）。
 * <p>
 * 只给"日期 + 当期星数 + 当日增量"三样：
 * 折线图只需要日期和星数定位，增量是悬浮提示/副标题用的附加信息；
 * fork / issue 的历史不在这个图上，混进来会让一个简单折线变成四不像。
 */
@Data
@Schema(description = "星标趋势点")
public class StarPointVO {

    @Schema(description = "快照日期")
    private LocalDate date;

    @Schema(description = "当日 star 数")
    private Integer starCount;

    @Schema(description = "相对前一天快照的增量；没有前一天快照时为 0")
    private Integer increment1d;
}
