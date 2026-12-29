package com.reporadar.modules.clean.rule;

import com.reporadar.config.RadarProperties;
import com.reporadar.modules.collect.entity.RrRepo;

import java.time.LocalDate;
import java.util.Map;

/**
 * 规则执行上下文：把规则需要的一切显式传进来，规则自己不去查库。
 * <p>
 * 为什么不让规则直接注入 Mapper 查数据：
 * 1）规则是"纯函数"才好测——不用起 Spring、不用造库，new 一个上下文就能断言，
 *    而 03 文档对 M2 的验收标准之一就是"规则有单测"；
 * 2）一轮清洗要判 50 个仓库，如果每条规则都查一次库，就是 350 次 SQL，
 *    而像"当日同名出现次数"这种聚合数据，提前算一次就够；
 * 3）排查"这个仓库为什么被拒"时，只要打印上下文就能复现现场。
 *
 * @param repo          仓库实体（来自 rr_repo，license、star、pushed_at 等判断依据都在里面）
 * @param today         清洗日期，用来算"距今多少天"；不用 LocalDate.now()，
 *                      这样补跑历史日期时行为也正确
 * @param props         清洗阈值配置，改阈值不改代码
 * @param fullNameCount 当日候选里每个 full_name 出现的次数，用于识别重复
 */
public record CleanContext(RrRepo repo,
                           LocalDate today,
                           RadarProperties.Clean props,
                           Map<String, Integer> fullNameCount) {
}