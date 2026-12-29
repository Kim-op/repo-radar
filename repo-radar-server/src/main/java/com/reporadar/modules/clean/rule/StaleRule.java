package com.reporadar.modules.clean.rule;

import com.reporadar.modules.clean.enums.RejectReason;
import com.reporadar.modules.collect.entity.RrRepo;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

/**
 * 规则 4：长期停更的仓库拒掉。
 * <p>
 * 为什么用"距今天数 &gt; 阈值"而不是"pushed_at 早于某个固定日期"：
 * 阈值来自配置，回放历史数据或换个环境演示时只改配置；写死日期的话，
 * 过半年这个项目自己就全部过期了，等于规则失效。
 * <p>
 * 为什么不看 github_updated_at：那个字段会被 Star 变化、改描述这类操作刷新，
 * 看着"昨天更新过"，实际代码一年没动。pushed_at 才是唯一能代表"代码真的在动"的时间。
 */
@Component
public class StaleRule implements CleanRule {

    @Override
    public int order() {
        return 40;
    }

    @Override
    public CleanVerdict check(CleanContext ctx) {
        RrRepo repo = ctx.repo();
        LocalDateTime pushedAt = repo.getPushedAt();

        // 没有推送时间 = 数据缺失，不能据此判停更。
        // 这里放行而不是拒掉，是因为"数据缺"和"项目死"是两件事，
        // 缺数据应该在采集侧修，不该在这里静默丢仓库
        if (pushedAt == null) {
            return CleanVerdict.pass();
        }

        // 只比较日期部分：同一天不同小时不该算成差一天
        long days = ChronoUnit.DAYS.between(pushedAt.toLocalDate(), ctx.today());

        // days 可能为负（GitHub 时间比本地时间略超前），负数是正常情况，直接放行
        if (days > ctx.props().getStaleDays()) {
            return CleanVerdict.reject(RejectReason.STALE,
                    "最近推送 " + pushedAt.toLocalDate() + "，距今 " + days
                            + " 天，超过阈值 " + ctx.props().getStaleDays() + " 天");
        }

        return CleanVerdict.pass();
    }
}