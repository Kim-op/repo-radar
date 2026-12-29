package com.reporadar.modules.clean.service;

import com.reporadar.modules.clean.vo.CleanItemVO;
import com.reporadar.modules.clean.vo.CleanResultVO;

import java.time.LocalDate;
import java.util.List;

/**
 * 清洗服务（M2）。
 * <p>
 * 只做两件事：跑一遍规则并把结论落库、把结论查出来给人看。
 * 评分、入选是 M3 的事，这里不掺和——模块边界清楚，后面 M3 才好单独验收。
 */
public interface CleanService {

    /**
     * 对指定日期的候选执行清洗。
     *
     * @param date 清洗日期，传 null 时由调用方或实现类取今天
     * @return 汇总结果（总数 / 通过 / 拒绝原因分布 / 耗时）
     */
    CleanResultVO clean(LocalDate date);

    /**
     * 查询某天的清洗明细。
     *
     * @param date   日期
     * @param passed 传 null 表示通过和拒绝都要；true 只看通过的；false 只看被拒的
     */
    List<CleanItemVO> listResults(LocalDate date, Boolean passed);
}