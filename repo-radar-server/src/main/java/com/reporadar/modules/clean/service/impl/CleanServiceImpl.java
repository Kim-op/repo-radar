package com.reporadar.modules.clean.service.impl;

import com.reporadar.config.RadarProperties;
import com.reporadar.modules.clean.entity.RrRepoCleanResult;
import com.reporadar.modules.clean.mapper.RrRepoCleanResultMapper;
import com.reporadar.modules.clean.rule.CleanContext;
import com.reporadar.modules.clean.rule.CleanRule;
import com.reporadar.modules.clean.rule.CleanVerdict;
import com.reporadar.modules.clean.service.CleanService;
import com.reporadar.modules.clean.vo.CleanItemVO;
import com.reporadar.modules.clean.vo.CleanResultVO;

import com.reporadar.modules.collect.entity.RrRepo;
import com.reporadar.modules.collect.mapper.RrRepoMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 清洗服务实现（M2）。
 * <p>
 * 一次清洗 = 取当日候选 → 逐条跑规则链 → 结论落库 → 汇总统计。
 * <p>
 * 三个设计要点：
 * 1）规则链短路：第一个命中的规则就是结论，后面的不再跑，也不重复记原因；
 * 2）不加 @Transactional：整个过程不调外部接口，但每条的写入是独立的，
 *    用唯一键 + 先查再写保证幂等，比开一个大事务更稳（一条失败不影响其他条落库）；
 * 3）方法级 synchronized：和 M1 一样防并发重入，单实例够用，多实例要换 Redis 锁。
 */
@Slf4j
@Service
public class CleanServiceImpl implements CleanService {

    private final RrRepoMapper repoMapper;
    private final RrRepoCleanResultMapper cleanResultMapper;
    private final RadarProperties props;

    /** 已按 order() 排好序的规则链，注入一次、用一辈子，不在循环里排序 */
    private final List<CleanRule> rules;

    /**
     * 手写构造器而不是 @RequiredArgsConstructor，是因为 rules 注入进来后还要排序：
     * Spring 只认 @Order 注解和 Ordered 接口，不认我们自定义的 order() 方法，
     * 所以顺序必须自己排。放在构造器里只排一次，别放到每次调用里做无用功。
     */
    public CleanServiceImpl(RrRepoMapper repoMapper,
                            RrRepoCleanResultMapper cleanResultMapper,
                            RadarProperties props,
                            List<CleanRule> rules) {
        this.repoMapper = repoMapper;
        this.cleanResultMapper = cleanResultMapper;
        this.props = props;
        this.rules = rules.stream()
                .sorted(Comparator.comparingInt(CleanRule::order))
                .toList();
        // 启动时打一行，能直接看出"这一版到底装了几条规则、什么顺序"
        log.info("清洗规则加载完成，共 {} 条，执行顺序：{}", this.rules.size(),
                this.rules.stream().map(r -> r.getClass().getSimpleName()).toList());
    }

    @Override
    public synchronized CleanResultVO clean(LocalDate date) {
        long start = System.currentTimeMillis();

        LocalDate today = date == null ? LocalDate.now() : date;

        List<RrRepo> repos = repoMapper.selectByCandidateDate(today);
        if (repos.isEmpty()) {
            log.warn("{} 没有候选数据，先跑 M1 采集再清洗", today);
            CleanResultVO empty = new CleanResultVO();
            empty.setDate(today);
            empty.setRuleVersion(props.getClean().getRuleVersion());
            empty.setRejectStats(Map.of());
            return empty;
        }

        Map<String, Integer> fullNameCount = new HashMap<>();
        for (RrRepo repo : repos) {
            fullNameCount.merge(repo.getFullName(), 1, Integer::sum);
        }

        int passedCount = 0;
        Map<String, Integer> rejectStats = new HashMap<>();

        for (RrRepo repo : repos) {
            CleanContext ctx = new CleanContext(repo, today, props.getClean(), fullNameCount);
            CleanVerdict verdict = judge(ctx);
            if (verdict.passed()) {
                passedCount++;
            } else {
                rejectStats.merge(verdict.reason().name(), 1, Integer::sum);
            }
            saveResult(repo, today, verdict);
        }

        CleanResultVO result = new CleanResultVO();
        result.setDate(today);
        result.setTotal(repos.size());
        result.setPassed(passedCount);
        result.setRejected(repos.size() - passedCount);
        result.setRejectStats(rejectStats);
        result.setRuleVersion(props.getClean().getRuleVersion());
        result.setCostMs(System.currentTimeMillis() - start);


        return result;
    }

    /**
     * 跑规则链，返回第一条拒绝结论；全部通过则返回 pass()。
     * <p>
     * 短路是关键：一个仓库既停更又无许可证时，只报排在前面的那条（STALE），
     * 保证"每一条被拒记录只有一个原因"，后面做统计时才不会重复计数。
     */
    private CleanVerdict judge(CleanContext ctx) {
        for (CleanRule rule : rules) {
            CleanVerdict verdict = rule.check(ctx);
            if (!verdict.passed()) {
                return verdict;
            }
        }
        return CleanVerdict.pass();
    }

    /**
     * 落一条清洗结论，按 (repo_id, clean_date) 幂等。
     * <p>
     * 这里有个容易踩的坑：更新时必须用 update(record, false)（不忽略 null），
     * 因为重跑清洗后某个仓库可能从"被拒"变成"通过"，
     * 此时 rejectReason 要写回 null；如果用 update(record, true) 忽略 null，
     * 旧的 STALE 会一直留在库里，M3 读到的就是错的结论。
     * 之所以敢用 false，是因为 record 是从库里查出来的（createTime 有值），
     * 不会把 createTime 覆盖成 null。
     */
    private void saveResult(RrRepo repo, LocalDate date, CleanVerdict verdict) {
        RrRepoCleanResult existing = cleanResultMapper.selectByRepoAndDate(repo.getId(), date);

        // 有就更新、没有就新建，实体复用已有记录，避免手工 new 时漏字段
        RrRepoCleanResult record = existing != null ? existing : new RrRepoCleanResult();
        record.setRepoId(repo.getId());
        record.setCleanDate(date);
        // 库里存 0/1，不存 true/false：和项目其他布尔列保持同一写法
        record.setPassed(verdict.passed() ? 1 : 0);
        record.setRejectReason(verdict.reason() == null ? null : verdict.reason().name());
        // 明细截断到列宽（varchar(512)）：超长会让 MySQL 抛 Data too long，
        // 那时报的错和真实原因无关，反而把真正的问题盖掉
        record.setRejectDetail(truncate(verdict.detail(), 500));
        record.setRuleVersion(props.getClean().getRuleVersion());

        try {
            if (existing == null) {
                cleanResultMapper.insertSelective(record);
            } else {
                cleanResultMapper.update(record, false);
            }
        } catch (DuplicateKeyException e) {
            // 并发下两个线程同时插入同一条，唯一键会拦住后者。
            // 这种情况说明另一个线程已经写好了同样的结论，忽略即可，不能让整轮清洗失败
            log.warn("{} 的 {} 清洗结论已被并发写入，跳过", repo.getFullName(), date);
        }
    }

    /** 截断到列宽内，null 原样返回（通过时 rejectDetail 就是 null） */
    private String truncate(String text, int maxLength) {
        if (text == null) {
            return null;
        }
        return text.length() <= maxLength ? text : text.substring(0, maxLength);
    }


    @Override
    public List<CleanItemVO> listResults(LocalDate date, Boolean passed) {
        // 日期默认今天；Boolean 转成 0/1 交给 SQL，null 保持 null 表示"不筛选"
        LocalDate target = date == null ? LocalDate.now() : date;
        Integer passedFlag = passed == null ? null : (passed ? 1 : 0);
        return cleanResultMapper.selectItemViewByDate(target, passedFlag);
    }
}