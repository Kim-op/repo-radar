package com.reporadar.modules.issuecase.mapper;

import com.mybatisflex.core.BaseMapper;
import com.reporadar.modules.issuecase.entity.RrIssuePrLink;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * Issue-PR 关系表 Mapper。
 */
@Mapper
public interface RrIssuePrLinkMapper extends BaseMapper<RrIssuePrLink> {

    /** 某条 Issue 的全部关联 PR，按可信度从高到低（STRONG 排在前面，成案时优先用） */
    @Select("""
            SELECT * FROM rr_issue_pr_link
            WHERE issue_id = #{issueId}
            ORDER BY FIELD(confidence_level, 'STRONG', 'MEDIUM', 'WEAK', 'NONE'), id ASC
            """)
    List<RrIssuePrLink> selectByIssueId(@Param("issueId") Long issueId);

    /**
     * 重算前先清掉这条 Issue 的关系。
     * 关系是每轮按当前 PR 数据重新推的，旧关系不清会累积成"历史上认为有关系"的噪音，
     * 和"重新拉评论覆盖"是同一个思路。
     */
    @Delete("DELETE FROM rr_issue_pr_link WHERE issue_id = #{issueId}")
    int deleteByIssueId(@Param("issueId") Long issueId);
}