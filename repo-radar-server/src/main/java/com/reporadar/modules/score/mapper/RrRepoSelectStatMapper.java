package com.reporadar.modules.score.mapper;

import com.reporadar.modules.score.vo.SelectStatVO;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 历史入选统计表 Mapper（rr_repo_select_stat，V3 新建）。
 * <p>
 * 为什么这里没有实体类和 BaseMapper：
 * 这张表是 rr_repo_score 的物化结果，读写都只有固定几条整表级 SQL——
 * 写只有"清空 + 按真值重灌"一种姿势，读只有"按次数取前 N"一种姿势。
 * 给它配一个实体、再配一套 insert/update 反而开了一条"手工改计数"的歪路，
 * 迟早有人手改一列，然后统计和评分表对不上。故意只留这三条 SQL。
 */
@Mapper
public interface RrRepoSelectStatMapper {

    /**
     * 清空统计表。
     * <p>
     * 重算必须"先全清再重灌"：某仓库从某天起再没入选过，
     * 它的行在重灌结果里就不该存在，只 UPDATE 不 DELETE 会留下幽灵行。
     * 表是物化结果、不是事实数据，整表重来的代价很小（几百到几万行）。
     */
    @Delete("DELETE FROM rr_repo_select_stat")
    int deleteAll();

    /**
     * 按 rr_repo_score 的真值重灌统计。
     * <p>
     * 口径就一条：数"入选（selected = 1）的不同评分日期数"。
     * 用 COUNT(DISTINCT score_date) 而不是 COUNT(*)：同一个仓库同一天不同规则版本各留了一条，
     * 那是同一"天"的入选，不该算两次。
     *
     * @return 重灌写入的行数
     */
    @Insert("""
            INSERT INTO rr_repo_select_stat (repo_id, selected_count, first_selected_date, last_selected_date)
            SELECT repo_id,
                   COUNT(DISTINCT score_date),
                   MIN(score_date),
                   MAX(score_date)
            FROM rr_repo_score
            WHERE selected = 1
            GROUP BY repo_id
            """)
    int rebuildFromScore();

    /**
     * 取"入选次数最多"的前 N 个仓库。
     * <p>
     * 排序除了次数，还叠了 star 和 repo_id：
     * 两个仓库都入过 3 次时，star 多的排前面更符合直觉；
     * 再平就按 id 升序——保证同一份数据每次查出来顺序完全一样，截图/对数不会跳。
     */
    @Select("""
            SELECT st.repo_id,
                   r.full_name,
                   r.html_url,
                   r.language,
                   r.star_count,
                   st.selected_count,
                   st.first_selected_date,
                   st.last_selected_date
            FROM rr_repo_select_stat st
            JOIN rr_repo r ON r.id = st.repo_id
            WHERE r.deleted = 0
            ORDER BY st.selected_count DESC, r.star_count DESC, st.repo_id ASC
            LIMIT #{limit}
            """)
    List<SelectStatVO> selectTop(@Param("limit") int limit);
}
