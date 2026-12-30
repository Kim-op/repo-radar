package com.reporadar.modules.article.mapper;

import com.mybatisflex.core.BaseMapper;
import com.reporadar.modules.article.entity.RrDailyIssueItem;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 刊期项目 Mapper。
 */
@Mapper
public interface RrDailyIssueItemMapper extends BaseMapper<RrDailyIssueItem> {

    /** 同一期同一仓库唯一（uk_daily_repo），重跑时据此复用已有 item 行 */
    @Select("SELECT * FROM rr_daily_issue_item WHERE daily_issue_id = #{issueId} AND repo_id = #{repoId} LIMIT 1")
    RrDailyIssueItem selectByIssueAndRepo(@Param("issueId") Long issueId, @Param("repoId") Long repoId);

    /** 按期查全部项目，按展示顺序返回（M4 生成时复用，M6 列表也用） */
    @Select("SELECT * FROM rr_daily_issue_item WHERE daily_issue_id = #{issueId} ORDER BY item_order ASC")
    List<RrDailyIssueItem> selectByIssueId(@Param("issueId") Long issueId);
}