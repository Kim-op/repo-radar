package com.reporadar.modules.article.mapper;

import com.mybatisflex.core.BaseMapper;
import com.reporadar.modules.article.entity.RrRepoArticle;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 项目卡 Mapper。
 */
@Mapper
public interface RrRepoArticleMapper extends BaseMapper<RrRepoArticle> {

    /** 一张刊期项目最多一张卡（uk_daily_item），生成前先查它决定 insert 还是 update */
    @Select("SELECT * FROM rr_repo_article WHERE daily_issue_item_id = #{dailyIssueItemId} LIMIT 1")
    RrRepoArticle selectByDailyItemId(@Param("dailyIssueItemId") Long dailyIssueItemId);

    /**
     * 按刊期查全部卡片，JOIN 出仓库名和刊期日期，供列表接口一次返回。
     * <p>
     * 用 &lt;script&gt; 包 foreach/动态标签的规矩和 M5 一样：注解 SQL 里写动态标签必须包 script。
     * 这里日期条件是固定的，不需要 foreach，所以不用 script；保留这个说明是怕以后加 IN 条件时再踩。
     */
    @Select("""
            SELECT a.*, r.full_name AS repo_full_name, r.language AS repo_language,
                   r.star_count AS star_count, i.issue_date AS issue_date
            FROM rr_repo_article a
            JOIN rr_daily_issue_item it ON it.id = a.daily_issue_item_id
            JOIN rr_daily_issue i ON i.id = it.daily_issue_id
            JOIN rr_repo r ON r.id = a.repo_id
            WHERE i.issue_date = #{issueDate}
            ORDER BY it.item_order ASC, a.id ASC
            """)
    List<ArticleListRow> selectListByDate(@Param("issueDate") java.time.LocalDate issueDate);

    /**
     * 速读回填候选：还没有速读、且卡已经是 APPROVED 的记录（即 WRITER_V1 时代产出的老卡）。
     * <p>
     * 只挑 APPROVED 是有意的：PENDING/REJECTED 的卡下次重跑会自己补上速读，
     * 没必要花一次模型调用去压一张可能被改写的卡。
     */
    @Select("""
            SELECT a.*, r.full_name AS repo_full_name
            FROM rr_repo_article a
            JOIN rr_repo r ON r.id = a.repo_id
            WHERE a.quick_read_json IS NULL
              AND a.review_status = 'APPROVED'
            ORDER BY a.id ASC
            """)
    List<ArticleListRow> selectQuickReadMissing();

    /** 回填写库：只动这一列（外加 update_time），不碰任何已定稿的字段 */
    @Update("UPDATE rr_repo_article SET quick_read_json = #{quickReadJson}, update_time = NOW() WHERE id = #{id}")
    int updateQuickReadJson(@Param("id") Long id, @Param("quickReadJson") String quickReadJson);

    /** 总卡数（回填进度分母） */
    @Select("SELECT COUNT(*) FROM rr_repo_article")
    int countAll();

    /** 已有速读的卡数（回填进度分子） */
    @Select("SELECT COUNT(*) FROM rr_repo_article WHERE quick_read_json IS NOT NULL")
    int countWithQuickRead();

    /** 列表查询的投影行：实体字段 + 三个 JOIN 出来的展示字段 */
    class ArticleListRow extends RrRepoArticle {
        private String repoFullName;
        private String repoLanguage;
        private Integer starCount;
        private java.time.LocalDate issueDate;

        public String getRepoFullName() {
            return repoFullName;
        }

        public void setRepoFullName(String v) {
            this.repoFullName = v;
        }

        public String getRepoLanguage() {
            return repoLanguage;
        }

        public void setRepoLanguage(String v) {
            this.repoLanguage = v;
        }

        public Integer getStarCount() {
            return starCount;
        }

        public void setStarCount(Integer v) {
            this.starCount = v;
        }

        public java.time.LocalDate getIssueDate() {
            return issueDate;
        }

        public void setIssueDate(java.time.LocalDate v) {
            this.issueDate = v;
        }
    }
}