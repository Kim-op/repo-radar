package com.reporadar.modules.issuecase.enums;

/**
 * 案例的修复结论状态。
 * <p>
 * 和 EvidenceLevel 是两个正交维度，别混：
 * 证据等级说"我们手里有多少材料"，修复状态说"这件事到底解决没有"。
 * 真实数据里四种组合都会出现，比如"证据很充分但这个 bug 至今没修"= STRONG + UNRESOLVED。
 * <p>
 * INSUFFICIENT 对应验收里的「证据不足标未确认」——只有描述、没有任何可验证材料时用它，
 * 宁可标未确认，也不许从标题猜根因。
 */
public enum FixStatus {

    /** 有已合并的 PR / 明确修复说明，根因和改法都能指回原文 */
    CONFIRMED("已确认修复"),
    /** 有堆栈或复现步骤，能推断根因，但没有可验证的修复（评论里说"好像是 X 导致的"） */
    INFERRED("推断结论"),
    /** Issue 仍然 OPEN，且没有任何修复线索 */
    UNRESOLVED("未解决"),
    /** 只有一句描述，什么都判断不了 —— 未确认 */
    INSUFFICIENT("未确认");

    private final String label;

    FixStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}