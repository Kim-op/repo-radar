package com.reporadar.modules.issuecase.rule;

import com.reporadar.modules.issuecase.entity.RrIssue;
import com.reporadar.modules.issuecase.entity.RrIssueComment;
import com.reporadar.modules.issuecase.entity.RrPullRequest;
import com.reporadar.modules.issuecase.enums.EvidenceLevel;
import com.reporadar.modules.issuecase.enums.FixStatus;

import java.util.ArrayList;
import java.util.List;

/**
 * 证据评级：把一条 Issue（+评论+关联 PR）判成"证据几档、修复状态如何"。
 * <p>
 * 为什么评级要单独成类、且只吃内存对象：
 * 这是 M5 的验收核心（"证据等级正确"），必须能脱离数据库和网络被复查——
 * 给它三个对象就能重算，规则写错了改一处就不会漏；
 * 反过来，如果评级散在 service 里跟着落库逻辑走，永远没法单独验证。
 * <p>
 * 判定依据只用 issue/comment/pr 三层，不看模型、不看 star 数——
 * 证据等级只该反映"材料够不够"，不该被项目热度污染。
 */
public final class CaseGrader {

    /** 正文短于这个长度，直接判"未确认"：一句话的 Issue 提取不出任何东西 */
    public static final int MIN_BODY_LENGTH = 20;

    private CaseGrader() {
    }

    /**
     * 评级结果：等级 + 修复状态 + 判定依据。
     * 带上 reasons 是为了"可审计"——每条结论都能回答"凭什么这么判"。
     */
    public record Grade(EvidenceLevel level, FixStatus status, List<String> reasons) {
    }

    /**
     * 评级主入口。
     *
     * @param issue        待评 Issue
     * @param comments     已入库的评论（可为空列表）
     * @param mainPr       最强关联 PR，可为 null
     * @param hasClosedFix 是否存在"已合并"的修复（mainPr.merged=1）
     */
    public static Grade grade(RrIssue issue, List<RrIssueComment> comments,
                              RrPullRequest mainPr, boolean hasClosedFix) {
        List<String> reasons = new ArrayList<>();

        int bodyLength = IssueText.meaningfulLength(issue.getBodyText());
        if (bodyLength < MIN_BODY_LENGTH) {
            reasons.add("正文去模板后只剩 " + bodyLength + " 字，提取不出可验证信息");
            return new Grade(EvidenceLevel.NONE, FixStatus.INSUFFICIENT, reasons);
        }

        // 堆栈和复现步骤都可能出现在正文里，也可能出现在第一条回复里（很多人正文只写一句话，报错贴评论里）
        String issueText = (issue.getBodyText() == null ? "" : issue.getBodyText());
        String commentText = comments.stream()
                .map(RrIssueComment::getCommentText)
                .reduce("", (a, b) -> a + "\n" + (b == null ? "" : b));
        String combined = issueText + "\n" + commentText;

        boolean stack = IssueText.hasStackTrace(combined);
        boolean repro = IssueText.hasReproSteps(combined);
        if (stack) {
            reasons.add("命中报错/堆栈特征");
        }
        if (repro) {
            reasons.add("命中复现步骤/预期结果特征");
        }
        if (hasClosedFix) {
            reasons.add("存在已合并的修复 PR #" + mainPr.getPrNumber());
        }

        boolean open = "OPEN".equalsIgnoreCase(issue.getState());

        // ① 堆栈 + 复现 + 已合并修复：能照着复现、也知道怎么修的，最强
        if (stack && repro && hasClosedFix) {
            return new Grade(EvidenceLevel.STRONG, FixStatus.CONFIRMED, reasons);
        }
        // ② 堆栈 + 复现但没有修复证据：材料足够复现，但结论只能推断
        if (stack && repro) {
            reasons.add("有可复现材料但没有已合并的修复，结论只能推断");
            return new Grade(EvidenceLevel.STRONG, open ? FixStatus.UNRESOLVED : FixStatus.INFERRED, reasons);
        }
        // ③ 只有其一 + 已合并修复：证据偏少，但修复是硬证据，升到 MEDIUM
        if (hasClosedFix) {
            reasons.add("只有单一证据（堆栈或复现二者之一），但修复可验证，定为 MEDIUM");
            return new Grade(EvidenceLevel.MEDIUM, FixStatus.CONFIRMED, reasons);
        }
        // ④ 只有其一、没有修复：能看出"哪里错了"，看不出"为什么"
        if (stack || repro) {
            reasons.add("只有单一证据且无修复线索，结论不可确认");
            return new Grade(EvidenceLevel.WEAK, open ? FixStatus.UNRESOLVED : FixStatus.INFERRED, reasons);
        }

        // ⑤ 只有描述：验收口径里的"未确认"，宁可空着也不猜
        reasons.add("只有文字描述，既无报错也无复现步骤，判定为未确认");
        return new Grade(EvidenceLevel.NONE, FixStatus.INSUFFICIENT, reasons);
    }
}