package com.reporadar.modules.issuecase.mapper;

import com.mybatisflex.core.BaseMapper;
import com.reporadar.modules.issuecase.entity.RrIssueCase;
import com.reporadar.modules.issuecase.vo.CaseVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 案例表 Mapper。
 */
@Mapper
public interface RrIssueCaseMapper extends BaseMapper<RrIssueCase> {

    /** UK uk_issue_case 保证一条 Issue 最多一个案例，upsert 第一步 */
    @Select("SELECT * FROM rr_issue_case WHERE issue_id = #{issueId} LIMIT 1")
    RrIssueCase selectByIssueId(@Param("issueId") Long issueId);

    /**
     * 把一批仓库的案例拼上仓库名/Issue 编号/PR 编号，一次查完。
     * <p>
     * 为什么不在 SQL 里再拼证据：证据是一对多，拼进来会笛卡尔积放大行数，
     * 由 service 按 case_id 再查一次更清晰（案例数量本来就少，N+1 可以接受）。
     * <p>
     * 注意最外层的 &lt;script&gt;：注解里的 SQL 要写动态标签（这里是 foreach），
     * 必须用 &lt;script&gt; 包一层，否则 MyBatis 不会解析标签，
     * 会原样带着 #{id} 去绑定参数，启动不报错、调用才抛
     * "Parameter 'id' not found"。踩过一次就记在这。
     */
    @Select("""
            <script>
            SELECT c.id,
                   c.repo_id,
                   c.issue_id,
                   c.pr_id,
                   c.case_title,
                   c.problem_summary,
                   c.root_cause,
                   c.fix_summary,
                   c.module_name,
                   c.problem_type,
                   c.fix_status,
                   c.confidence_level,
                   c.learning_value,
                   c.review_status,
                   r.full_name        AS repo_full_name,
                   i.issue_number     AS issue_number,
                   i.title            AS issue_title,
                   i.state            AS issue_state,
                   p.pr_number        AS pr_number
            FROM rr_issue_case c
            JOIN rr_repo r ON r.id = c.repo_id
            JOIN rr_issue i ON i.id = c.issue_id
            LEFT JOIN rr_pull_request p ON p.id = c.pr_id
            WHERE c.repo_id IN
            <foreach collection="repoIds" item="rid" open="(" separator="," close=")">#{rid}</foreach>
            ORDER BY FIELD(c.confidence_level, 'STRONG', 'MEDIUM', 'WEAK', 'NONE'),
                     c.id ASC
            </script>
            """)
    List<CaseVO> selectByRepoIds(@Param("repoIds") List<Long> repoIds);

    /** 统计某仓库的案例数，验收时核对"每个入选项 2~3 个案例"用 */
    @Select("SELECT COUNT(*) FROM rr_issue_case WHERE repo_id = #{repoId}")
    int countByRepo(@Param("repoId") Long repoId);
}