package com.reporadar.modules.clean.rule;

import com.reporadar.modules.clean.enums.RejectReason;
import com.reporadar.modules.collect.entity.RrRepo;
import org.springframework.stereotype.Component;

/**
 * 规则 5：空壳仓库拒掉。
 * <p>
 * "空壳"在数据上的表现是：有人在刷 Star，但仓库里没东西可看。分两层判：
 * 第一层看 Star 是否够门槛——连关注度都没有，谈不上参考价值；
 * 第二层看信息量——Star 够了但描述几乎没有、也没有主页，基本是刷星的空仓。
 * <p>
 * 两层都必须是"或"的关系而不是"与"：Star 少就足够拒了，不需要再看描述，
 * 否则会放进来一堆几十 Star 的仓库，让后面的评分和模型白干活。
 */
@Component
public class ShellRule implements CleanRule {

    @Override
    public int order() {
        return 50;
    }

    @Override
    public CleanVerdict check(CleanContext ctx) {
        RrRepo repo = ctx.repo();

        // Star 可能为 null（老数据或接口字段缺失），当 0 处理，
        // 绝不能直接拆箱，否则 null 会抛 NPE 把整轮清洗打断
        int star = repo.getStarCount() == null ? 0 : repo.getStarCount();

        // 第一层：关注度不够
        if (star < ctx.props().getMinStar()) {
            return CleanVerdict.reject(RejectReason.SHELL,
                    "Star=" + star + "，低于门槛 " + ctx.props().getMinStar());
        }

        // 描述和主页都做空值归一，避免后面反复判 null
        String desc = repo.getDescription() == null ? "" : repo.getDescription().trim();
        String homepage = repo.getHomepage() == null ? "" : repo.getHomepage().trim();

        // 第二层：Star 够但几乎没信息，两个条件同时成立才拒。
        // 只判描述为空会误杀"描述没写但有正经官网"的项目
        if (desc.length() < ctx.props().getMinDescriptionLength() && homepage.isEmpty()) {
            return CleanVerdict.reject(RejectReason.SHELL,
                    "Star=" + star + " 但描述长度仅 " + desc.length()
                            + "（门槛 " + ctx.props().getMinDescriptionLength() + "）且没有主页");
        }

        return CleanVerdict.pass();
    }
}