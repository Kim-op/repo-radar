package com.reporadar.modules.article.mapper;

import com.mybatisflex.core.BaseMapper;
import com.reporadar.modules.article.entity.RrDailyIssue;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;

/**
 * 每日刊期 Mapper。
 */
@Mapper
public interface RrDailyIssueMapper extends BaseMapper<RrDailyIssue> {

    /** uk_issue_date：一天只有一期，生成前按日期查，有就复用，没有就建 DRAFT 骨架 */
    @Select("SELECT * FROM rr_daily_issue WHERE issue_date = #{issueDate} LIMIT 1")
    RrDailyIssue selectByDate(@Param("issueDate") LocalDate issueDate);
}