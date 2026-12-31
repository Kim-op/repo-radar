package com.reporadar.modules.feed.mapper;

import com.reporadar.modules.article.entity.RrDailyIssue;
import com.reporadar.modules.article.entity.RrRepoArticle;
import com.reporadar.modules.collect.entity.RrRepo;
import com.reporadar.modules.score.entity.RrRepoScore;
import lombok.Data;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * 推文流 Mapper（M6）。
 * <p>
 * 为什么单独建一个 Mapper 而不是复用 M4 的 RrRepoArticleMapper：
 * M4 的查询是"生成视角"——按日期拿全部卡片，不管发不发布；
 * M6 的查询是"读者视角"——只认 publish_status=PUBLISHED 的刊期 + review_status=APPROVED 的卡。
 * 两个视角的过滤条件不一样，硬塞进一个 SQL 会变成一堆 if 拼条件，不如各写一份、各自可读。
 * <p>
 * 只读：M6 全是 SELECT，本模块不写任何业务表（发布动作在 M8 审核后台）。
 */
@Mapper
public interface FeedMapper {

    /**
     * 已经发布过的所有刊期日期，倒序。
     * <p>
     * 只认 PUBLISHED：DRAFT 的刊期是审核后台才看得到的草稿，读者侧不能出现在日期切换器里，
     * 否则点进去会看到"今天什么都没发"的空白页，还会泄露没审过的内容标题。
     */
    @Select("""
            SELECT DISTINCT issue_date
            FROM rr_daily_issue
            WHERE publish_status = 'PUBLISHED'
            ORDER BY issue_date DESC
            """)
    List<LocalDate> selectPublishedDates();

    /** 某天的已发布刊期；没有或还是草稿都返回 null，由调用方决定给什么提示 */
    @Select("""
            SELECT *
            FROM rr_daily_issue
            WHERE issue_date = #{date} AND publish_status = 'PUBLISHED'
            LIMIT 1
            """)
    RrDailyIssue selectPublishedIssue(@Param("date") LocalDate date);

    /**
     * 某天刊期下的全部展示行：刊期项目 + 卡片 + 仓库 + 当日评分，按 item_order 排。
     * <p>
     * LEFT JOIN 评分而不是 INNER JOIN：评分记录理论上一定存在（M3 先跑），
     * 但如果哪天评分被重跑清过，卡片不应该跟着"消失"——缺分就显示 null，页面还在。
     */
    @Select("""
            SELECT a.*,
                   r.full_name AS repo_full_name,
                   r.html_url  AS repo_html_url,
                   r.language  AS repo_language,
                   r.star_count AS star_count,
                   s.total_score AS total_score,
                   it.item_order AS item_order
            FROM rr_daily_issue i
            JOIN rr_daily_issue_item it ON it.daily_issue_id = i.id
            JOIN rr_repo_article a ON a.daily_issue_item_id = it.id
            JOIN rr_repo r ON r.id = it.repo_id
            LEFT JOIN rr_repo_score s ON s.id = it.score_id
            WHERE i.issue_date = #{date}
              AND i.publish_status = 'PUBLISHED'
              AND a.review_status = 'APPROVED'
            ORDER BY it.item_order ASC, a.id ASC
            """)
    List<FeedRow> selectFeedRows(@Param("date") LocalDate date);

    /**
     * 全部仓库的案例统计（案例条数 + 强证据条数）。
     * <p>
     * 为什么全表 GROUP BY 而不是按当日 10 个仓库 IN 查：
     * rr_issue_case 是"按天累积"的表，单机原型也就几百行，全量聚合一次比动态拼 IN 更简单，
     * 也不会因为 IN 列表太长触发 SQL 长度问题。真上量再换成带上界的日期过滤。
     */
    @Select("""
            SELECT repo_id,
                   COUNT(*) AS case_count,
                   COALESCE(SUM(confidence_level = 'STRONG'), 0) AS strong_count
            FROM rr_issue_case
            GROUP BY repo_id
            """)
    List<RepoCaseStat> selectCaseStats();

    @Select("SELECT * FROM rr_repo WHERE id = #{repoId} AND deleted = 0 LIMIT 1")
    RrRepo selectRepoById(@Param("repoId") Long repoId);

    @Select("""
            SELECT *
            FROM rr_repo_score
            WHERE repo_id = #{repoId} AND score_date = #{date}
            LIMIT 1
            """)
    RrRepoScore selectScoreOfDate(@Param("repoId") Long repoId, @Param("date") LocalDate date);

    /**
     * 某仓库挂在某期上的卡片（不看发布状态）。
     * <p>
     * 详情页和列表页的过滤口径不同：列表只给已发布的，
     * 但用户点进详情（比如从后台预览链接进来）时，卡片本身是审过的 APPROVED 就该能看到内容，
     * 是否"对外可见"由外层刊期状态控制——这里只负责把卡片查出来。
     */
    @Select("""
            SELECT a.*,
                   r.full_name AS repo_full_name,
                   r.html_url  AS repo_html_url,
                   r.language  AS repo_language,
                   r.star_count AS star_count,
                   s.total_score AS total_score,
                   it.item_order AS item_order
            FROM rr_daily_issue i
            JOIN rr_daily_issue_item it ON it.daily_issue_id = i.id
            JOIN rr_repo_article a ON a.daily_issue_item_id = it.id
            JOIN rr_repo r ON r.id = it.repo_id
            LEFT JOIN rr_repo_score s ON s.id = it.score_id
            WHERE i.issue_date = #{date} AND it.repo_id = #{repoId}
            LIMIT 1
            """)
    FeedRow selectFeedRowOfRepo(@Param("date") LocalDate date, @Param("repoId") Long repoId);

    /**
     * 某仓库最近一次出现在哪一期（不限发布状态）。
     * <p>
     * 用途：详情页不传日期时，自动定位到"这个仓库最近一次上刊"的那天。
     * 这里不过滤 PUBLISHED，是因为详情页允许从后台预览链接进入草稿期的卡片；
     * 真正对外可见与否，由列表口径（selectFeedRows）保证。
     */
    @Select("""
            SELECT i.issue_date
            FROM rr_daily_issue i
            JOIN rr_daily_issue_item it ON it.daily_issue_id = i.id
            WHERE it.repo_id = #{repoId}
            ORDER BY i.issue_date DESC
            LIMIT 1
            """)
    LocalDate selectLatestIssueDateOfRepo(@Param("repoId") Long repoId);

    /**
     * 某仓库的每日快照（详情页星标趋势的数据源），取最近 30 条。
     * <p>
     * 为什么按 DESC + LIMIT 取、再在 Java 侧反转：直接 ASC + LIMIT 取到的是"最早的 30 条"，
     * 一个仓库快照攒到几百条后，图表会永远停在几个月前。DESC 取最近 30 条才是读者想看的"最近这段"。
     * <p>
     * 为什么用快照表而不是现查 GitHub：GitHub REST/GraphQL 都没有"星标历史"接口，
     * 唯一的办法是自己每天存一条；rr_repo_daily_snapshot 本来就是 M1 采集时按日 upsert 的，
     * 这里只是把已经存下来的历史读出来画线。
     */
    @Select("""
            SELECT snapshot_date, star_count, star_increment_1d, star_increment_7d
            FROM rr_repo_daily_snapshot
            WHERE repo_id = #{repoId}
            ORDER BY snapshot_date DESC
            LIMIT 30
            """)
    List<StarPointRow> selectStarSnapshots(@Param("repoId") Long repoId);

    /** 星标快照投影：只留画线要用的四列，raw_payload 那种大 JSON 不查 */
    @Data
    class StarPointRow {
        private LocalDate snapshotDate;
        private Integer starCount;
        private Integer starIncrement1d;
        private Integer starIncrement7d;
    }

    /**
     * 展示行：卡片实体 + JOIN 出来的仓库/评分字段。
     * <p>
     * 继承 RrRepoArticle 而不是重新声明 20 个字段：卡片字段以后加一个（比如封面图），
     * 这里自动就有，不用两处同步。MyBatis 按列名驼峰映射，父类字段照样能填。
     */
    @Data
    class FeedRow extends RrRepoArticle {
        private String repoFullName;
        private String repoHtmlUrl;
        private String repoLanguage;
        private Integer starCount;
        private BigDecimal totalScore;
        private Integer itemOrder;
    }

    /** 案例统计投影：一个仓库的案例总数 + 强证据条数 */
    @Data
    class RepoCaseStat {
        private Long repoId;
        private Integer caseCount;
        private Integer strongCount;
    }
}