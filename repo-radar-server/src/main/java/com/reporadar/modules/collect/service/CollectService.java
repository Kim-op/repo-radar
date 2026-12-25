package com.reporadar.modules.collect.service;

import com.reporadar.modules.collect.vo.CandidateVO;
import com.reporadar.modules.collect.vo.CollectResultVO;

import java.time.LocalDate;
import java.util.List;

/**
 * 采集服务（M1）。
 * <p>
 * 抽接口不是为了"看起来分层"，而是因为后面 M3 打分、M4 生成都要复用"拿当天候选"这个能力，
 * 依赖接口比依赖实现类更容易替换实现、也方便写单元测试。
 */
public interface CollectService {

    /**
     * 采集当天候选。重复调用是幂等的：已存在的仓库做更新，已有的快照和候选记录跳过。
     */
    CollectResultVO collectToday();

    /**
     * 查询某天的候选列表（含仓库展示字段）。
     */
    List<CandidateVO> listCandidates(LocalDate date);
}