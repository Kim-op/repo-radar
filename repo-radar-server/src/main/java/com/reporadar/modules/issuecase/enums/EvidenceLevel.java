package com.reporadar.modules.issuecase.enums;

/**
 * 证据等级。
 * <p>
 * 判定口径（M5 的验收核心）：
 * STRONG   —— 有堆栈 + 有复现步骤（+ 最好还有已合并的修复），能照着复现
 * MEDIUM   —— 有堆栈或复现步骤之一，且有已合并的修复
 * WEAK     —— 只有堆栈或只有复现步骤，没有修复
 * NONE     —— 只有一句描述，既没堆栈也没复现步骤 → 案例只能标"未确认"
 * <p>
 * 为什么不用 0~100 分：分数看着精细，其实没人能解释"78 分和 82 分差在哪"。
 * 四档 + 每档写清判定条件，评审时可以一句一句对，这才叫可审计。
 */
public enum EvidenceLevel {

    STRONG("证据充分", 3),
    MEDIUM("证据较充分", 2),
    WEAK("证据偏弱", 1),
    NONE("未确认", 0);

    private final String label;
    /** 排序权重，越大越强。用来给候选案例排名，也是"取前 N 个"的依据 */
    private final int rank;

    EvidenceLevel(String label, int rank) {
        this.label = label;
        this.rank = rank;
    }

    public String getLabel() {
        return label;
    }

    public int getRank() {
        return rank;
    }
}