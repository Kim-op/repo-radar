package com.reporadar.modules.clean.enums;

/**
 * 清洗拒绝原因。
 * <p>
 * 为什么用枚举而不是直接写字符串：
 * 1）落库存的是枚举名，代码里拼错在编译期就报错，不会出现 "NO_LICENCE" 这种脏数据；
 * 2）接口返回、日志、统计都用同一个来源，改中文文案只改一处；
 * 3）以后想统计"今天有多少条被停更卡住"，直接 GROUP BY reject_reason 就行。
 * <p>
 * 枚举的声明顺序不代表执行顺序，执行顺序由每条规则的 order() 决定（见 CleanRule）。
 * @author Cammy
 */
public enum RejectReason {

    /** 作者主动归档，或仓库被平台禁用：Star 再高也不该推荐 */
    ARCHIVED("仓库已归档或被禁用"),

    /** owner 是自动化账号：这类账号提交的仓库没有学习价值 */
    BOT("账号疑似机器人"),

    /** fork 仓库，或同一天同一仓库出现多次 */
    DUPLICATE("与同日其他候选重复"),

    /** 太久没推送，读它等于读死代码 */
    STALE("超过阈值未推送，视为停更"),

    /** Star 太少，或描述/主页几乎为空，大概率是刷出来的空壳 */
    SHELL("空壳仓库，信息量不足"),

    /** 没有开源许可证：能看不能用，不适合推荐给别人参考 */
    NO_LICENSE("没有开源许可证，不可安全使用"),

    /** 描述以推广引流为主 */
    MARKETING("描述以推广引流为主");

    /** 中文说明，给接口返回和日志用；落库只存枚举名 */
    private final String desc;

    RejectReason(String desc) {
        this.desc = desc;
    }

    public String getDesc() {
        return desc;
    }
}