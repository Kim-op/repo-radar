package com.reporadar.modules.clean.rule;

import com.reporadar.modules.clean.enums.RejectReason;
import org.springframework.stereotype.Component;

/**
 * 规则 6：没有开源许可证的仓库拒掉。
 * <p>
 * 为什么这条单独成规则：许可证决定"能不能用"。没有许可证的仓库默认是"保留所有权利"，
 * 读它的代码学思路可以，但把代码抄进公司项目就是侵权。我们的定位是"给人参考学习"，
 * 所以必须明确标出"无证不可用"，而不是含糊地推荐出去。
 * <p>
 * 判定放得比较宽：只判断"有没有"，不判断"是哪一种"。MIT 和 GPL 的差别很大，
 * 但那是展示层该提示的事（M4 生成项目卡时再写清楚许可证类型），
 * 清洗阶段只负责把"完全没证"的筛掉。
 */
@Component
public class LicenseRule implements CleanRule {

    @Override
    public int order() {
        return 60;
    }

    @Override
    public CleanVerdict check(CleanContext ctx) {
        String license = ctx.repo().getLicenseKey();

        // 两个都判：GitHub 没识别出许可证时返回 null，
        // 但有些数据源会给空字符串，只判 null 会漏掉后者
        if (license == null || license.isBlank()) {
            return CleanVerdict.reject(RejectReason.NO_LICENSE,
                    "license_key 为空，默认保留所有权利，代码不可复用");
        }

        return CleanVerdict.pass();
    }
}