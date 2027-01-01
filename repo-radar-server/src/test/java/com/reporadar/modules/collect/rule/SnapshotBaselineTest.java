package com.reporadar.modules.collect.rule;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 7 日增量折算的五个边界。
 * <p>
 * 这段逻辑的失败后果不是"报错"，而是"全站评分静默掉档"：
 * 2027-01-01 那天因为只认精确 7 天前，增量全体为 0，热度从 60 分掉到 20 分、总分从 80 档掉到 60 档，
 * 页面上看不出任何异常，只是"今天分数怎么这么低"。所以这里要把边界钉死。
 */
class SnapshotBaselineTest {

    @Test
    @DisplayName("正好 7 天：原样返回，不做折算")
    void exactSevenDays() {
        assertEquals(4914, SnapshotBaseline.estimate7d(20693, 15779, 7));
    }

    @Test
    @DisplayName("跨度 8 天：按 7/8 折算（漏跑一天的口径纠偏）")
    void spanEightDays() {
        // 8 天涨 8000 → 折成 7 天涨 7000
        assertEquals(7000, SnapshotBaseline.estimate7d(18000, 10000, 8));
    }

    @Test
    @DisplayName("跨度 3 天：按 7/3 放大，仍属可折算范围")
    void spanThreeDays() {
        assertEquals(2333, SnapshotBaseline.estimate7d(2000, 1000, 3));
    }

    @Test
    @DisplayName("跨度越界（<3 或 >28）：返回 null，宁可算 0 也不误导")
    void spanOutOfRange() {
        assertNull(SnapshotBaseline.estimate7d(2000, 1000, 2));
        assertNull(SnapshotBaseline.estimate7d(2000, 1000, 29));
        assertNull(SnapshotBaseline.estimate7d(2000, 1000, 0));
    }

    @Test
    @DisplayName("基线缺失或掉星：缺失返回 null，掉星保留负值交给评分规则判断")
    void missingOrNegative() {
        assertNull(SnapshotBaseline.estimate7d(2000, null, 7));
        assertEquals(-700, SnapshotBaseline.estimate7d(9300, 10000, 7));
    }

    @Test
    @DisplayName("新建不足 7 天的仓库：累计 star 就是 7 日增量，不再因为没基线而判 0")
    void newbornRepoUsesStarCount() {
        LocalDate today = LocalDate.of(2027, 1, 1);
        // 12-28 建仓、攒了 4347 颗星：这 4 天都在窗口内，增量就是 4347
        assertEquals(4347, SnapshotBaseline.newborn(4347, LocalDate.of(2026, 12, 28), today));
        // 正好 7 天前建的也算（窗口边界包含）
        assertEquals(1200, SnapshotBaseline.newborn(1200, LocalDate.of(2026, 12, 25), today));
        // 建了 8 天以上：累计 star 里混了窗口外的历史，不能当 7 日增量
        assertNull(SnapshotBaseline.newborn(9000, LocalDate.of(2026, 12, 24), today));
        // 创建时间缺失：无从判断
        assertNull(SnapshotBaseline.newborn(9000, null, today));
    }
}
