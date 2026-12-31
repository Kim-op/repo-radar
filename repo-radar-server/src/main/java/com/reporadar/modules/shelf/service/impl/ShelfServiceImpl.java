package com.reporadar.modules.shelf.service.impl;

import com.reporadar.common.exception.BusinessException;
import com.reporadar.common.exception.ErrorCode;
import com.reporadar.config.RadarProperties;
import com.reporadar.modules.shelf.mapper.ShelfMapper;
import com.reporadar.modules.shelf.service.ShelfService;
import com.reporadar.modules.shelf.vo.ShelfGroupVO;
import com.reporadar.modules.shelf.vo.ShelfItemVO;
import com.reporadar.modules.shelf.vo.ShelfListVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 书架实现。
 * <p>
 * 三个约定，都是"以后不出事"的角度：
 * <ol>
 *   <li><b>分栏顺序写死</b>（收藏 → 稍后读 → 读过 → 不感兴趣）：这是使用顺序，不是数据顺序。
 *       收藏是"我认它"，稍后读是"还没看"，读过是"看完了"，不感兴趣是"别再推"。</li>
 *   <li><b>一条 SQL 查全，Java 侧分组</b>：数据量是单人几十条，一次查完再分比四次查更快，
 *       也不会出现"四次查询之间有人新增标记，页面上条数对不上"。</li>
 *   <li><b>开关关掉时接口不报错</b>：返回 {@code enabled=false}，前端隐藏入口。
 *       一键回退不该把页面打成一个红字错误页。</li>
 * </ol>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ShelfServiceImpl implements ShelfService {

    /** 本地版单用户，和 M7 用同一个标识 */
    private static final String LOCAL_USER = "local";

    /**
     * 书架上显示的栏（顺序即产品语义，改它要一起改前端说明）。
     * <p>
     * 「不感兴趣」默认<b>不在这里</b>：书架是"我留着要看的"，而不感兴趣是"别再推给我"，
     * 放进书架等于把垃圾桶摆在书架上。它仍然是一个合法的标记（详情页照样能点），
     * 只是不进书架——要用 switch {@code radar.shelf.show-not-interested=true} 才多出这一栏。
     */
    private static final Map<String, String> SHELF_TYPES = new LinkedHashMap<>();

    /** 四类合法标记：写操作（移出）的白名单用它，不受"是否显示"影响 */
    private static final Set<String> ALL_TYPES = Set.of("FAVORITE", "READ_LATER", "READ", "NOT_INTERESTED");

    static {
        SHELF_TYPES.put("FAVORITE", "收藏");
        SHELF_TYPES.put("READ_LATER", "稍后读");
        SHELF_TYPES.put("READ", "读过");
    }

    private final RadarProperties props;
    private final ShelfMapper shelfMapper;

    @Override
    public ShelfListVO list() {
        ShelfListVO vo = new ShelfListVO();
        if (!props.getShelf().isEnabled()) {
            // 功能关掉时连库都不查：开关的意义就是"当它不存在"
            vo.setEnabled(false);
            return vo;
        }
        vo.setEnabled(true);

        List<ShelfMapper.ShelfRow> rows = shelfMapper.selectShelf(LOCAL_USER);
        Map<String, ShelfGroupVO> buckets = new LinkedHashMap<>();
        for (Map.Entry<String, String> e : SHELF_TYPES.entrySet()) {
            ShelfGroupVO g = new ShelfGroupVO();
            g.setType(e.getKey());
            g.setLabel(e.getValue());
            buckets.put(e.getKey(), g);
        }
        // 开关打开时才多出「不感兴趣」这一栏，位置固定在最后（它不属于"要看的"那三类）
        if (props.getShelf().isShowNotInterested()) {
            ShelfGroupVO g = new ShelfGroupVO();
            g.setType("NOT_INTERESTED");
            g.setLabel("不感兴趣");
            buckets.put("NOT_INTERESTED", g);
        }

        int total = 0;
        for (ShelfMapper.ShelfRow row : rows) {
            ShelfGroupVO g = buckets.get(row.getFeedbackType());
            if (g == null) {
                if (ALL_TYPES.contains(row.getFeedbackType())) {
                    // 合法标记但这一栏没开（默认的「不感兴趣」就是这种情况）：静默跳过，不是异常
                    log.debug("书架隐藏标记类型 {}（repoId={}），可用 radar.shelf.show-not-interested 打开",
                            row.getFeedbackType(), row.getRepoId());
                } else {
                    // 库里出现了代码不认识的类型（比如以后加了新标记）：跳过并留一条日志，
                    // 而不是把它塞进某一栏里凑数
                    log.warn("书架遇到未知标记类型 {}（repoId={}），已跳过", row.getFeedbackType(), row.getRepoId());
                }
                continue;
            }
            g.getItems().add(toItem(row));
            g.setCount(g.getCount() + 1);
            total++;
        }
        vo.setTotal(total);
        vo.setGroups(new ArrayList<>(buckets.values()));
        return vo;
    }

    @Override
    public boolean pin(Long repoId, boolean pinned) {
        requireEnabled();
        if (repoId == null) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "repoId 不能为空");
        }
        // 幂等：置顶已置顶的、取消已取消的，都按"已经是目标状态"处理，不报错也不重复插
        int exists = shelfMapper.countPin(LOCAL_USER, repoId);
        if (pinned && exists == 0) {
            shelfMapper.insertPin(LOCAL_USER, repoId);
        } else if (!pinned && exists > 0) {
            shelfMapper.deletePin(LOCAL_USER, repoId);
        }
        return pinned;
    }

    @Override
    public void remove(Long repoId, String feedbackType) {
        requireEnabled();
        if (repoId == null || feedbackType == null) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "repoId 与 feedbackType 都不能为空");
        }
        if (!ALL_TYPES.contains(feedbackType)) {
            // 白名单校验：不然拼个错的类型进来，DELETE 影响 0 行却返回成功，看着像"取消了其实没删"
            throw new BusinessException(ErrorCode.PARAM_ERROR, "未知的标记类型：" + feedbackType);
        }
        int rows = shelfMapper.deleteFeedback(LOCAL_USER, repoId, feedbackType);
        // 顺手把置顶也撤掉：这个仓库已经从书架里移走了，留着置顶记录只会变脏数据
        if (shelfMapper.countPin(LOCAL_USER, repoId) > 0
                && shelfMapper.selectShelf(LOCAL_USER).stream()
                .noneMatch(r -> r.getRepoId().equals(repoId))) {
            shelfMapper.deletePin(LOCAL_USER, repoId);
        }
        log.info("书架移除 repoId={} type={}，DELETE 命中 {} 行", repoId, feedbackType, rows);
    }

    private void requireEnabled() {
        if (!props.getShelf().isEnabled()) {
            throw new BusinessException(ErrorCode.STATE_NOT_ALLOWED,
                    "书架已在配置里关闭（radar.shelf.enabled=false），改回 true 并重启即可恢复");
        }
    }

    private ShelfItemVO toItem(ShelfMapper.ShelfRow row) {
        ShelfItemVO item = new ShelfItemVO();
        item.setRepoId(row.getRepoId());
        item.setRepoFullName(row.getRepoFullName());
        item.setDescription(row.getDescription());
        item.setLanguage(row.getLanguage());
        item.setStarCount(row.getStarCount());
        item.setFeedbackType(row.getFeedbackType());
        item.setFeedbackDate(row.getFeedbackDate());
        item.setArticleId(row.getArticleId());
        item.setArticleTitle(row.getArticleTitle());
        item.setPinned(Boolean.TRUE.equals(row.getPinned()));
        return item;
    }
}
