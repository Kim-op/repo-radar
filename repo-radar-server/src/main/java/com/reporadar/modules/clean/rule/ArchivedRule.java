package com.reporadar.modules.clean.rule;

import com.reporadar.modules.clean.enums.RejectReason;
import com.reporadar.modules.collect.entity.RrRepo;
import org.springframework.stereotype.Component;

/**
 * 规则 1：归档 / 禁用仓库直接拒。
 * <p>
 * 排在最前面（order=10）的原因：这两个标记是作者或平台给出的"终态结论"，
 * 一个归档仓库就算有 10 万 Star 也不该推荐——它已经明确不维护了。
 * 放在最前面判，日志里报出来的原因就是最根本的那个。
 */
@Component
public class ArchivedRule implements CleanRule {

    @Override
    public int order() {
        return 10;
    }

    @Override
    public CleanVerdict check(CleanContext ctx) {
        RrRepo repo = ctx.repo();

        // 归档：作者主动按下"只读"，表示不再接受改动
        // 用 Integer.valueOf(1).equals(...) 而不是 == 1：字段可能为 null（老数据没这个字段），
        // 直接 == 会自动拆箱，null 时抛 NullPointerException
        if (Integer.valueOf(1).equals(repo.getIsArchived())) {
            return CleanVerdict.reject(RejectReason.ARCHIVED, "is_archived=1，仓库已归档");
        }

        // 禁用：通常是违反 GitHub 政策被平台关停，页面对外都打不开
        if (Integer.valueOf(1).equals(repo.getIsDisabled())) {
            return CleanVerdict.reject(RejectReason.ARCHIVED, "is_disabled=1，仓库已被平台禁用");
        }

        // 两个标记都不成立才算过，交给下一条规则
        return CleanVerdict.pass();
    }
}