package com.reporadar.modules.shelf.service;

import com.reporadar.modules.shelf.vo.ShelfListVO;

/**
 * 我的书架（读者侧）。
 * <p>
 * 定位很清楚：它**不产生任何新数据**，只是把 M7 已经埋好的标记按"人的用法"重新组织一遍。
 * 所以它没有自己的写入模型（唯一写操作是置顶 / 取消某一类标记），也不会和详情页的按钮打架。
 */
public interface ShelfService {

    /** 整页数据：四个分栏 + 总数 + 功能开关 */
    ShelfListVO list();

    /** 置顶 / 取消置顶，返回最终是否置顶 */
    boolean pin(Long repoId, boolean pinned);

    /** 取消某一类标记（从书架里移走一项） */
    void remove(Long repoId, String feedbackType);
}
