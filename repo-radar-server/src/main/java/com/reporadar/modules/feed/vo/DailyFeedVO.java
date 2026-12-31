package com.reporadar.modules.feed.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 每日推文（一期）VO。
 * <p>
 * 一期 = 一条 rr_daily_issue + N 条 rr_daily_issue_item + 每项一张项目卡。
 * 前端首屏就是拿它渲染：标题、副标题、日期切换、卡片列表。
 */
@Data
@Schema(description = "每日推文（一期）")
public class DailyFeedVO {

    @Schema(description = "刊期日期")
    private LocalDate date;

    @Schema(description = "这一期的标题")
    private String title;

    @Schema(description = "副标题")
    private String subtitle;

    @Schema(description = "发布状态：只有 PUBLISHED 才会被读者接口返回")
    private String publishStatus;

    @Schema(description = "发布时间")
    private LocalDateTime publishedAt;

    @Schema(description = "本期项目数")
    private int itemCount;

    /**
     * 空态原因。
     * <p>
     * 只给前端一句人话，不给错误码：读者侧"这天还没发"不是异常，是正常状态。
     * 前端按 itemCount=0 + emptyReason 渲染空态，而不是弹报错。
     */
    @Schema(description = "没有内容时的原因说明，正常有内容时为 null")
    private String emptyReason;

    @Schema(description = "本期项目卡片，按展示顺序")
    private List<FeedItemVO> items;
}