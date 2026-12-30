package com.reporadar.modules.score.entity;

import com.mybatisflex.annotation.Id;
import com.mybatisflex.annotation.KeyType;
import com.mybatisflex.annotation.Table;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 仓库每日评分（rr_repo_score）。
 * <p>
 * 表在 V1 里就建好了（第 5 张表），M3 才第一次往里写，所以不用新建表。
 * <p>
 * 为什么分数用 BigDecimal 而不是 double：
 * 数据库列是 DECIMAL(6,2)，用 double 接会有两个麻烦——
 * ① 0.35 这种权重乘出来的结果带二进制误差（39.99999999999999），
 *   直接落库会被 MySQL 按四舍五入陆成 40.00，但我这边算出来的 total 和库里存的对不上，
 *    排查"为什么列表里的分和明细里的分差 0.01"要花很久；
 * ② BigDecimal 的 scale 是显式的，我能控制"统一保留两位"，不用到处写格式化。
 * <p>
 * 注意这张表没有 update_time 列，只有 create_time，所以实体里也就没有那个字段——
 * 实体只写表里有的东西，多出来的字段不会报错但会让人误以为"有更新时间可以查"。
 */
@Data
@Table("rr_repo_score")
public class RrRepoScore {

    @Id(keyType = KeyType.Auto)
    private Long id;

    /** 对应 rr_repo.id */
    private Long repoId;

    /** 评分日期，与候选的 candidate_date、清洗的 clean_date 对齐 */
    private LocalDate scoreDate;

    /** 热度分 0~100 */
    private BigDecimal heatScore;

    /** 健康分 0~100 */
    private BigDecimal healthScore;

    /** 学习分 0~100 */
    private BigDecimal learningScore;

    /** 风险扣分 0~上限于配置，注意是"要减掉的分"，不是"得到的分数" */
    private BigDecimal riskPenalty;

    /** 总分 = 热度×w1 + 健康×w2 + 学习×w3 − 风险，已裁到 0~100 */
    private BigDecimal totalScore;

    /** 评分规则版本，如 SCORE_V1；权重一改必须换版本，否则新旧结果没法比 */
    private String scoreRuleVersion;

    /**
     * 分项明细 JSON：四个维度的分数 + 每条依据 + 本次生效的权重 + 归一化基准。
     * 用 String 接 JSON 列是因为 MyBatis Flex 不做 JSON 类型转换，
     * 直接把 JSON 文本写进去，MySQL 会自己校验合法性（写的不是合法 JSON 会直接报错，正好当校验用）。
     */
    private String scoreDetail;

    /** 是否入选当日前 N：1 是 / 0 否。用 Integer 对齐项目里其他布尔列 */
    private Integer selected;

    private LocalDateTime createTime;
}