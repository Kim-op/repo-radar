package com.reporadar.modules.clean.rule;

import com.reporadar.modules.clean.enums.RejectReason;
import com.reporadar.modules.collect.entity.RrRepo;
import org.springframework.stereotype.Component;

/**
 * 规则 3：重复仓库拒掉。
 * <p>
 * 分两种"重复"：
 * 1）fork 仓库——本质是父仓库的副本，推荐它等于推荐同一个项目两次；
 *    M1 的搜索条件里已经带了 fork:false，但那是"渠道层过滤"，
 *    以后加了手工导入渠道或改了搜索条件，这里兜底一次。
 * 2）同一仓库同一天出现多条——M1 已经按 GitHub 仓库 id 去重，
 *    但去重依赖 id 不为空；万一哪天接口返回缺 id，就会漏成两条。
 * <p>
 * 为什么用"预统计好的次数"而不是在规则里查库：
 * 见 CleanContext 的注释——规则保持纯函数，一次 SQL 换来 350 次判断不去查库。
 */
@Component
public class DuplicateRule implements CleanRule {

    @Override
    public int order() {
        return 30;
    }

    @Override
    public CleanVerdict check(CleanContext ctx) {
        RrRepo repo = ctx.repo();

        // 情况一：fork 仓库。注意这里用 equals 而不是 ==，字段可能是 null
        if (Integer.valueOf(1).equals(repo.getIsFork())) {
            return CleanVerdict.reject(RejectReason.DUPLICATE,
                    "is_fork=1，full_name=" + repo.getFullName() + " 是某个仓库的副本");
        }

        // 情况二：同一天同名的候选出现多次。
        // 取不到计数（map 里没这个 key）说明只出现一次，属于正常情况
        Integer count = ctx.fullNameCount().get(repo.getFullName());
        if (count != null && count > 1) {
            return CleanVerdict.reject(RejectReason.DUPLICATE,
                    "full_name=" + repo.getFullName() + " 同日出现 " + count + " 次");
        }

        return CleanVerdict.pass();
    }
}