package com.reporadar.modules.clean.rule;

import com.reporadar.modules.clean.enums.RejectReason;
import com.reporadar.modules.collect.entity.RrRepo;
import org.springframework.stereotype.Component;

import java.util.Locale;

/**
 * 规则 7：纯营销仓库拒掉。
 * <p>
 * 这条最难判，因为"营销"没有客观标准。做法是收窄到"可判定的形态"：
 * 描述里出现引流词（加微信、扫码、限时优惠……）<b>并且</b> Star 低于上限——
 * 真正的大项目描述里偶尔也会写 "subscribe"（订阅 release），但它们不靠这个拉客；
 * 而几十上百 Star 的仓库，描述里写"加微信领资料"，基本就是推广号。
 * <p>
 * 为什么只扫描述不扫 README：M2 阶段还没拉 README（那是 M4 的事），
 * 只用手上已有的数据判断。宁可漏杀，也不要为了这条规则多打 50 次 GitHub 接口——
 * 匿名配额只有 60 次/小时，一拉 README 就崩。
 * <p>
 * 排在最后（order=70）：营销词是最"表层"的特征，一个仓库如果既停更又无许可证，
 * 报"营销"就掩盖了真问题。所以让它最后跑，只有其他规则都放行时才会轮到它。
 */
@Component
public class MarketingRule implements CleanRule {

    @Override
    public int order() {
        return 70;
    }

    @Override
    public CleanVerdict check(CleanContext ctx) {
        RrRepo repo = ctx.repo();
        String desc = repo.getDescription();

        // 描述为空交给 ShellRule 去判，这里直接放行，
        // 否则同一个仓库会被两条规则各拒一次，日志里出现两种原因，容易误导
        if (desc == null || desc.isBlank()) {
            return CleanVerdict.pass();
        }

        // Star 的兜底处理同上面几条：null 当 0，不做拆箱
        int star = repo.getStarCount() == null ? 0 : repo.getStarCount();

        // 先判 Star 上限再扫关键词：Star 已经很高的项目直接跳过后面的字符串匹配
        if (star >= ctx.props().getMarketingStarCeiling()) {
            return CleanVerdict.pass();
        }

        // 中英文都要能匹配，所以统一转小写再比；中文没有大小写，转了也不影响
        String lower = desc.toLowerCase(Locale.ROOT);

        for (String keyword : ctx.props().getMarketingKeywords()) {
            if (lower.contains(keyword.toLowerCase(Locale.ROOT))) {
                return CleanVerdict.reject(RejectReason.MARKETING,
                        "Star=" + star + " 且描述命中引流词「" + keyword + "」");
            }
        }

        return CleanVerdict.pass();
    }
}