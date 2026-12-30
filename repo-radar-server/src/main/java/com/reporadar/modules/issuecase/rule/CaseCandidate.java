package com.reporadar.modules.issuecase.rule;

import com.reporadar.modules.issuecase.entity.RrIssue;
import com.reporadar.modules.issuecase.entity.RrIssueCase;
import com.reporadar.modules.issuecase.entity.RrIssueCaseEvidence;
import com.reporadar.modules.issuecase.entity.RrPullRequest;

import java.util.List;

/**
 * 一条"候选案例"：还没落库的完整成品（案例主体 + 证据 + 排名分）。
 * <p>
 * 为什么要有这个中间形态：一个仓库可能评出十几条候选，但只取前 2~3 条。
 * 先全部构建完、再排序截断，最后才落库——和 M3"先全算完再写"是同一个道理：
 * 如果边构建边写库，"哪些该被截掉"就变成了先到先得，重跑结果还可能不一样。
 */
public record CaseCandidate(
        /** 仓库 owner/repo，落库时用不到，日志和摘要里要显示 */
        String repoFullName,
        RrIssue issue,
        RrPullRequest mainPr,
        CaseGrader.Grade grade,
        LinkMatcher.Match mainMatch,
        /** 已组装好的案例实体（还没写库，id 为空） */
        RrIssueCase entity,
        /** 配套证据（caseId 待写库后回填） */
        List<RrIssueCaseEvidence> evidences,
        /** 排名分，决定这个仓库里哪几条能进最终案例 */
        int rankScore) {
}