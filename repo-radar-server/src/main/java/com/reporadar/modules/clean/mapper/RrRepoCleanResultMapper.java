package com.reporadar.modules.clean.mapper;

import com.mybatisflex.core.BaseMapper;
import com.reporadar.modules.clean.entity.RrRepoCleanResult;
import com.reporadar.modules.clean.vo.CleanItemVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;
import java.util.List;

/**
 * 清洗结果 Mapper。
 * <p>
 * 和 M1 的写法保持一致：继承 BaseMapper 拿基础增改，只在"按业务唯一键查"和
 * "联表查视图"这两类需求上写 @Select，不引入 QueryWrapper 拼接。
 */
@Mapper
public interface RrRepoCleanResultMapper extends BaseMapper<RrRepoCleanResult> {

    /**
     * 按仓库 + 日期查已有结论。
     * 清洗要幂等：重复跑同一日期时，已存在的记录做更新，不能插第二条
     * （表上虽然有唯一键兜底，但先查再写能避免绝大部分 DuplicateKeyException）。
     */
    @Select("SELECT * FROM rr_repo_clean_result WHERE repo_id = #{repoId} AND clean_date = #{cleanDate} LIMIT 1")
    RrRepoCleanResult selectByRepoAndDate(@Param("repoId") Long repoId, @Param("cleanDate") LocalDate cleanDate);

    /**
     * 按日期查清洗明细，并把仓库名等信息一起带出来。
     * <p>
     * passed 传 null 表示"通过与否都要"，SQL 里用 #{passed} IS NULL 做分支，
     * 这样一条 SQL 覆盖两种查询，不用在 Java 里拼两套语句。
     * <p>
     * 排序按 passed 倒序（通过的排前面），再按 id 升序，保证同样数据每次查出来顺序一致。
     */
    @Select("""
            SELECT c.id, c.repo_id, c.clean_date, c.passed, c.reject_reason, c.reject_detail, c.rule_version,
                   r.full_name, r.owner_login, r.star_count, r.language
            FROM rr_repo_clean_result c
            JOIN rr_repo r ON r.id = c.repo_id
            WHERE c.clean_date = #{cleanDate}
              AND (#{passed} IS NULL OR c.passed = #{passed})
            ORDER BY c.passed DESC, c.id ASC
            """)
    List<CleanItemVO> selectItemViewByDate(@Param("cleanDate") LocalDate cleanDate,
                                           @Param("passed") Integer passed);
}