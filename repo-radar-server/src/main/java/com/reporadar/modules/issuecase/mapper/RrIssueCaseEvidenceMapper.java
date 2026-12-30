package com.reporadar.modules.issuecase.mapper;

import com.mybatisflex.core.BaseMapper;
import com.reporadar.modules.issuecase.entity.RrIssueCaseEvidence;
import com.reporadar.modules.issuecase.vo.EvidenceVO;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 案例证据表 Mapper。
 */
@Mapper
public interface RrIssueCaseEvidenceMapper extends BaseMapper<RrIssueCaseEvidence> {

    /** 按展示顺序取某案例的全部证据（现象→讨论→修复） */
    @Select("""
            SELECT id, case_id, evidence_type, source_id, source_url, quote_text, evidence_order
            FROM rr_issue_case_evidence
            WHERE case_id = #{caseId}
            ORDER BY evidence_order ASC, id ASC
            """)
    List<EvidenceVO> selectByCaseId(@Param("caseId") Long caseId);

    /**
     * 重写前清空。
     * 证据没有唯一键（同一条评论可以引两次），靠"删干净再插"保证幂等，
     * 顺便避免"改了证据顺序后新旧两批并存"。
     */
    @Delete("DELETE FROM rr_issue_case_evidence WHERE case_id = #{caseId}")
    int deleteByCaseId(@Param("caseId") Long caseId);
}