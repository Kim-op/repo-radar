package com.reporadar.modules.shelf.service.impl;

import com.reporadar.common.exception.BusinessException;
import com.reporadar.config.RadarProperties;
import com.reporadar.modules.shelf.mapper.ShelfMapper;
import com.reporadar.modules.shelf.vo.ShelfGroupVO;
import com.reporadar.modules.shelf.vo.ShelfItemVO;
import com.reporadar.modules.shelf.vo.ShelfListVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * 书架的四个"以后容易改坏"的点：
 * ① 开关关掉时不能查库（开关的意义就是"当它不存在"）；
 * ② 分栏顺序和空栏必须稳定（前端按顺序渲染，少一栏就错位）；
 * ③ 库里出现代码不认识的类型时跳过而不是塞进某一栏；
 * ④ 置顶/取消置顶是幂等的（重复点不会插两条、也不会报错）。
 */
class ShelfServiceImplTest {

    private RadarProperties props;
    private ShelfMapper mapper;
    private ShelfServiceImpl service;

    @BeforeEach
    void setUp() {
        props = new RadarProperties();
        mapper = mock(ShelfMapper.class);
        service = new ShelfServiceImpl(props, mapper);
    }

    private ShelfMapper.ShelfRow row(long repoId, String fullName, String type) {
        ShelfMapper.ShelfRow r = new ShelfMapper.ShelfRow();
        r.setRepoId(repoId);
        r.setRepoFullName(fullName);
        r.setDescription("desc-" + repoId);
        r.setLanguage("Java");
        r.setStarCount(100);
        r.setFeedbackType(type);
        r.setFeedbackDate(LocalDate.of(2026, 12, 31));
        r.setPinned(false);
        return r;
    }

    @Test
    @DisplayName("开关关闭：返回 enabled=false 且完全不碰数据库")
    void listWhenDisabled() {
        props.getShelf().setEnabled(false);

        ShelfListVO vo = service.list();

        assertFalse(vo.isEnabled());
        assertEquals(0, vo.getTotal());
        assertTrue(vo.getGroups().isEmpty());
        verifyNoInteractions(mapper);
    }

    @Test
    @DisplayName("分栏：三栏顺序固定（不感兴趣默认不摆），空栏保留，计数只算命中项")
    void listGroupsOrderAndEmptyBucket() {
        when(mapper.selectShelf("local")).thenReturn(List.of(
                row(7, "a/b", "READ_LATER"),
                row(9, "c/d", "FAVORITE"),
                row(11, "e/f", "FAVORITE")));

        ShelfListVO vo = service.list();

        assertTrue(vo.isEnabled());
        assertEquals(3, vo.getTotal());
        assertEquals(List.of("FAVORITE", "READ_LATER", "READ"),
                vo.getGroups().stream().map(ShelfGroupVO::getType).toList());
        // 没有 READ 数据，但这一栏必须还在（count=0），否则前端标签会跳位
        ShelfGroupVO read = vo.getGroups().get(2);
        assertEquals("读过", read.getLabel());
        assertEquals(0, read.getCount());
        assertEquals(2, vo.getGroups().get(0).getCount());
        assertEquals(1, vo.getGroups().get(1).getCount());
        // 条目字段要跟着带出来，否则前端只能显示名字
        assertEquals("desc-9", vo.getGroups().get(0).getItems().get(0).getDescription());
        assertEquals(LocalDate.of(2026, 12, 31), vo.getGroups().get(0).getItems().get(0).getFeedbackDate());
    }

    @Test
    @DisplayName("不感兴趣默认被书架藏起来：不进任何一栏，也不计入 total")
    void listHidesNotInterestedByDefault() {
        when(mapper.selectShelf("local")).thenReturn(List.of(
                row(7, "a/b", "FAVORITE"),
                row(1, "x/y", "NOT_INTERESTED")));

        ShelfListVO vo = service.list();

        assertEquals(1, vo.getTotal());
        assertEquals(3, vo.getGroups().size());
        assertTrue(vo.getGroups().stream().flatMap(g -> g.getItems().stream())
                .noneMatch(i -> "NOT_INTERESTED".equals(i.getFeedbackType())));
    }

    @Test
    @DisplayName("开关打开后「不感兴趣」排在最后一栏，且能正常计入")
    void listShowsNotInterestedWhenSwitchOn() {
        props.getShelf().setShowNotInterested(true);
        when(mapper.selectShelf("local")).thenReturn(List.of(
                row(7, "a/b", "FAVORITE"),
                row(1, "x/y", "NOT_INTERESTED")));

        ShelfListVO vo = service.list();

        assertEquals(2, vo.getTotal());
        assertEquals(4, vo.getGroups().size());
        assertEquals("NOT_INTERESTED", vo.getGroups().get(3).getType());
        assertEquals(1, vo.getGroups().get(3).getCount());
    }

    @Test
    @DisplayName("未知标记类型：跳过并留日志，不塞进任何一栏")
    void listSkipUnknownType() {
        when(mapper.selectShelf("local")).thenReturn(List.of(
                row(7, "a/b", "FAVORITE"),
                row(8, "c/d", "SUPER_LIKE")));

        ShelfListVO vo = service.list();

        assertEquals(1, vo.getTotal());
        assertEquals(1, vo.getGroups().get(0).getCount());
        assertTrue(vo.getGroups().stream().flatMap(g -> g.getItems().stream())
                .noneMatch(i -> i.getRepoId() == 8L));
    }

    @Test
    @DisplayName("同一仓库有多个标记：只算一个项目，卡上带全部标记，跨栏各出现一次")
    void listAggregatesMultiMarkedRepo() {
        // repo 7：既收藏又读过（读过是自动的）；repo 9：只收藏
        when(mapper.selectShelf("local")).thenReturn(List.of(
                row(7, "a/b", "FAVORITE"),
                row(9, "c/d", "FAVORITE"),
                row(7, "a/b", "READ")));

        ShelfListVO vo = service.list();

        // 3 条标记 → 2 个项目：这是"书架重复项目"的正解
        assertEquals(2, vo.getTotal());
        assertEquals(2, vo.getGroups().get(0).getCount());  // 收藏栏：7 与 9
        assertEquals(1, vo.getGroups().get(2).getCount());  // 读过栏：只有 7

        ShelfGroupVO fav = vo.getGroups().get(0);
        ShelfItemVO repo7 = fav.getItems().stream().filter(i -> i.getRepoId().equals(7L)).findFirst().orElseThrow();
        // 标记按产品顺序（收藏 → 稍后读 → 读过），不是 SQL 返回顺序
        assertEquals(List.of("FAVORITE", "READ"), repo7.getTypes());
        assertEquals("FAVORITE", repo7.getFeedbackType());
        // 收藏栏里同一仓库只有一张卡，不能出现两遍
        assertEquals(1, fav.getItems().stream().filter(i -> i.getRepoId().equals(7L)).count());
    }

    @Test
    @DisplayName("自动读过的仓库：即使主行是手动收藏，也要挂「自动」小字")
    void listAutoFlagComesFromReadRow() {
        ShelfMapper.ShelfRow fav = row(7, "a/b", "FAVORITE");
        fav.setFeedbackDate(LocalDate.of(2027, 1, 1)); // 主行 = 最近的收藏
        ShelfMapper.ShelfRow read = row(7, "a/b", "READ");
        read.setAutoMarked(true);
        when(mapper.selectShelf("local")).thenReturn(List.of(fav, read));

        ShelfListVO vo = service.list();

        ShelfItemVO item = vo.getGroups().get(0).getItems().get(0);
        assertTrue(item.isAutoMarked());
    }

    @Test
    @DisplayName("置顶幂等：未置顶才插，已置顶不重复插")
    void pinIdempotent() {
        when(mapper.countPin("local", 7L)).thenReturn(0);
        assertTrue(service.pin(7L, true));
        verify(mapper, times(1)).insertPin("local", 7L);

        reset(mapper);
        when(mapper.countPin("local", 7L)).thenReturn(1);
        assertTrue(service.pin(7L, true));
        verify(mapper, never()).insertPin(any(), any());

        // 取消置顶时已经取消了 → 什么都不做，也不报错
        reset(mapper);
        when(mapper.countPin("local", 7L)).thenReturn(0);
        assertFalse(service.pin(7L, false));
        verify(mapper, never()).deletePin(any(), any());
    }

    @Test
    @DisplayName("取消标记：未知类型直接拒绝，避免 DELETE 0 行却返回成功")
    void removeRejectsUnknownType() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.remove(7L, "SUPER_LIKE"));
        assertEquals(2001, ex.getCode());
        verify(mapper, never()).deleteFeedback(any(), any(), any());
    }

    @Test
    @DisplayName("取消标记：只删这一种类型")
    void removeDeletesOnlyGivenType() {
        when(mapper.deleteFeedback("local", 7L, "READ_LATER")).thenReturn(1);
        when(mapper.countPin("local", 7L)).thenReturn(0);

        service.remove(7L, "READ_LATER");

        verify(mapper, times(1)).deleteFeedback("local", 7L, "READ_LATER");
        verify(mapper, never()).deleteFeedback("local", 7L, "FAVORITE");
    }

    @Test
    @DisplayName("开关关闭时写操作抛 STATE_NOT_ALLOWED，而不是静默成功")
    void writeRejectedWhenDisabled() {
        props.getShelf().setEnabled(false);
        BusinessException ex = assertThrows(BusinessException.class, () -> service.pin(7L, true));
        assertEquals(3002, ex.getCode());
    }
}
