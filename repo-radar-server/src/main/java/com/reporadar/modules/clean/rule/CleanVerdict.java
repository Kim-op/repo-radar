package com.reporadar.modules.clean.rule;

import com.reporadar.modules.clean.enums.RejectReason;

/**
 * 单条规则的判定结果。
 * <p>
 * 为什么用 record 而不是 boolean 或抛异常：
 * 1）只返回 boolean，调用方拿不到"为什么拒"，而日志和落库都必须写原因；
 * 2）用异常表达"业务上不该通过"是把正常分支当异常走，既有栈开销，语义也别扭；
 * 3）record 天然不可变，规则之间传递不会有副作用，单测断言也直观。
 *
 * @param passed 是否通过
 * @param reason 拒绝原因，通过时为 null
 * @param detail 拒绝明细，写清命中的实际值（哪个字段、多少、阈值多少），事后复盘全靠它
 */
public record CleanVerdict(boolean passed, RejectReason reason, String detail) {

    /** 通过用的单例。清洗一次要判 50 × 7 次，没必要每次都 new 一个"通过"对象 */
    private static final CleanVerdict PASS = new CleanVerdict(true, null, null);

    public static CleanVerdict pass() {
        return PASS;
    }

    public static CleanVerdict reject(RejectReason reason, String detail) {
        return new CleanVerdict(false, reason, detail);
    }
}