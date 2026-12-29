package com.reporadar.modules.clean.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;

/**
 * 一次清洗的执行结果（接口返回）。
 * <p>
 * 为什么要有这个 VO，而不是直接返回 Integer 总数：
 * 排查"今天为什么只剩 3 个候选"时，光知道"通过 3 个"没用，
 * 必须知道被谁卡掉了——所以带上按原因分组的统计。
 */
@Data
@Schema(description = "清洗执行结果")
public class CleanResultVO {

    @Schema(description = "清洗日期")
    private LocalDate date;

    @Schema(description = "参与清洗的候选总数")
    private int total;

    @Schema(description = "通过数量")
    private int passed;

    @Schema(description = "拒绝数量")
    private int rejected;

    @Schema(description = "按拒绝原因统计，key 是原因枚举名，value 是数量")
    private java.util.Map<String, Integer> rejectStats;

    @Schema(description = "本次使用的规则版本")
    private String ruleVersion;

    @Schema(description = "耗时（毫秒），不含前端网络往返")
    private long costMs;
}