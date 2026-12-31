package com.reporadar.modules.collect.rule;

import com.reporadar.config.RadarProperties;
import com.reporadar.modules.collect.rule.CollectQueryPlanner.QueryPlan;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 采集三档配额的计划器测试。
 * <p>
 * 这里测的全是"日期算得对不对、配额削得对不对"，不碰 GitHub：
 * 查询串少算一天、或者削配额削错了档位，线上表现就是"每天还是那批老项目"，
 * 而这种问题在人工看日志时几乎发现不了，只能靠断言钉住。
 */
class CollectQueryPlannerTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 31);

    private RadarProperties.Collect cfg(int newDays, int weekDays, int activeDays,
                                       int qNew, int qWeek, int qActive) {
        RadarProperties.Collect cfg = new RadarProperties.Collect();
        cfg.setNewDays(newDays);
        cfg.setWeekDays(weekDays);
        cfg.setActiveDays(activeDays);
        cfg.setQuotaNew(qNew);
        cfg.setQuotaWeek(qWeek);
        cfg.setQuotaActive(qActive);
        return cfg;
    }

    @Test
    @DisplayName("默认配额：2/7/30 天窗口，三档配额 20/15/15")
    void defaultPlan() {
        List<QueryPlan> plans = CollectQueryPlanner.triTier(TODAY, cfg(2, 7, 30, 20, 15, 15), 500, 50);

        assertEquals(3, plans.size());
        assertEquals("NEW", plans.get(0).tier());
        assertEquals("created:>=2026-12-29 fork:false", plans.get(0).query());
        assertEquals(20, plans.get(0).quota());

        assertEquals("WEEK", plans.get(1).tier());
        assertEquals("created:>=2026-12-24 fork:false", plans.get(1).query());
        assertEquals(15, plans.get(1).quota());

        assertEquals("ACTIVE", plans.get(2).tier());
        // pushed 用的是 > （严格大于），跟原来的两渠道写法保持一致，免得老逻辑和新逻辑口径不一致
        assertEquals("pushed:>2026-12-01 stars:>=500 fork:false", plans.get(2).query());
        assertEquals(15, plans.get(2).quota());
    }

    @Test
    @DisplayName("配额之和超过候选池：从最老的一档往回削，保住新面孔名额")
    void shrinkFromOldestTier() {
        // 20+20+20=60 > 50，应削掉 ACTIVE 的 10 条，NEW 与 WEEK 不动
        List<QueryPlan> plans = CollectQueryPlanner.triTier(TODAY, cfg(2, 7, 30, 20, 20, 20), 500, 50);

        assertEquals(20, plans.get(0).quota());
        assertEquals(20, plans.get(1).quota());
        assertEquals(10, plans.get(2).quota());
        assertEquals(50, plans.stream().mapToInt(QueryPlan::quota).sum());
    }

    @Test
    @DisplayName("削完 ACTIVE 还不够就继续削 WEEK，最老的先让位")
    void shrinkTwoTiers() {
        // 40+20+20=80 > 50：ACTIVE 清零，WEEK 削到 10
        List<QueryPlan> plans = CollectQueryPlanner.triTier(TODAY, cfg(2, 7, 30, 40, 20, 20), 500, 50);

        assertEquals(40, plans.get(0).quota());
        assertEquals(10, plans.get(1).quota());
        assertEquals(0, plans.get(2).quota());
    }

    @Test
    @DisplayName("第一档配额本身就超过候选池：按池子大小封顶")
    void capFirstTier() {
        List<QueryPlan> plans = CollectQueryPlanner.triTier(TODAY, cfg(2, 7, 30, 80, 15, 15), 500, 50);

        assertEquals(50, plans.get(0).quota());
        assertEquals(0, plans.get(1).quota());
        assertEquals(0, plans.get(2).quota());
        assertTrue(plans.stream().mapToInt(QueryPlan::quota).sum() <= 50);
    }

    @Test
    @DisplayName("窗口天数配成 0 时按当天算，不出现负数日期")
    void zeroDaysFallsBackToToday() {
        List<QueryPlan> plans = CollectQueryPlanner.triTier(TODAY, cfg(0, 0, 0, 20, 15, 15), 1000, 50);

        assertEquals("created:>=2026-12-31 fork:false", plans.get(0).query());
        assertEquals("created:>=2026-12-31 fork:false", plans.get(1).query());
        assertEquals("pushed:>2026-12-31 stars:>=1000 fork:false", plans.get(2).query());
    }
}
