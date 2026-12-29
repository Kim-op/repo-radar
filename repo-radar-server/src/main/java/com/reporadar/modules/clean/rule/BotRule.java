package com.reporadar.modules.clean.rule;

import com.reporadar.modules.clean.enums.RejectReason;
import org.springframework.stereotype.Component;

import java.util.Locale;

/**
 * 规则 2：机器人账号提交的仓库拒掉。
 * <p>
 * 为什么排第二（order=20）：机器人仓库的特征最确定——owner 名字本身就是证据，
 * 不需要看代码质量。Dependabot 这类账号一天能刷几千个仓库，混进推荐列表会很难看。
 * <p>
 * 判定用"后缀 + 名单"两段：
 * - 后缀能覆盖 GitHub App 自动加上的 [bot] 标识，以及人工命名习惯里的 -bot / _bot；
 * - 名单覆盖官方那几个不带后缀但明显是自动化的账号（如 dependabot）。
 * 两者都做成配置，是因为这类账号会不断冒新的，改配置比改代码快。
 */
@Component
public class BotRule implements CleanRule {

    @Override
    public int order() {
        return 20;
    }

    @Override
    public CleanVerdict check(CleanContext ctx) {
        String owner = ctx.repo().getOwnerLogin();

        // owner 为空说明数据本身有问题，不该由这条规则报错，
        // 直接放行让后面的规则去判（越权判空只会掩盖真正的数据问题）
        if (owner == null || owner.isBlank()) {
            return CleanVerdict.pass();
        }

        // 统一转小写再比：GitHub 的用户名大小写不敏感，但配置里写的是小写
        String lower = owner.toLowerCase(Locale.ROOT);

        // 第一段：后缀匹配，如 dependabot[bot]、xxx-bot
        for (String suffix : ctx.props().getBotSuffixes()) {
            if (lower.endsWith(suffix)) {
                return CleanVerdict.reject(RejectReason.BOT,
                        "owner=" + owner + " 命中机器人后缀 " + suffix);
            }
        }

        // 第二段：名单精确匹配，避免"某人的名字里恰好含 bot"被误杀
        if (ctx.props().getBotLogins().contains(lower)) {
            return CleanVerdict.reject(RejectReason.BOT,
                    "owner=" + owner + " 在机器人名单中");
        }

        return CleanVerdict.pass();
    }
}