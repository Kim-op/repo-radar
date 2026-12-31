package com.reporadar.modules.score.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.reporadar.config.RadarProperties;
import com.reporadar.modules.collect.entity.RrRepo;
import com.reporadar.modules.collect.entity.RrRepoDailySnapshot;
import com.reporadar.modules.collect.mapper.RrRepoDailySnapshotMapper;
import com.reporadar.modules.collect.mapper.RrRepoMapper;
import com.reporadar.modules.score.entity.RrRepoScore;
import com.reporadar.modules.score.enums.ScoreDimension;
import com.reporadar.modules.score.rule.ScoreRule;
import com.reporadar.modules.score.mapper.RrRepoScoreMapper;
import com.reporadar.modules.score.mapper.RrRepoSelectStatMapper;
import com.reporadar.modules.score.rule.*;
import com.reporadar.modules.score.service.ScoreService;
import com.reporadar.modules.score.vo.DailyTrendVO;
import com.reporadar.modules.score.vo.ScoreItemVO;
import com.reporadar.modules.score.vo.ScoreResultVO;
import com.reporadar.modules.score.vo.SelectStatVO;
import com.reporadar.modules.score.vo.StarTrendPointVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 评分服务实现（M3）。
 * <p>
 * 一次评分 = 取当日清洗通过的仓库 → 算当日归一化基准 → 逐条跑四个维度 → 全序排序
 * → 选出前 N → 落库。
 * <p>
 * 和 M2 的三个关键差异（面试常问"为什么这里不一样"）：
 * 1）M2 的规则是"判定"（短路、只留一条结论），这里是"计算"（四个维度全算、加权合成），
 *    所以没有 pass/fail，也不能短路；
 * 2）M2 每条结论互相独立，所以不开事务；这里"清零入选标记 + 重写全部评分"是一组必须一起生效的写，
 *    中途失败会留下"一条都没入选"的半成品，所以开事务；
 * 3）M2 只需要单条数据就能判定，这里的热度分要"当日最高增量"做分母，
 *    所以必须先把所有数据捞进内存、算出基准，再逐条打分——两阶段，不能一边读一边算。
 */
@Slf4j
@Service
public class ScoreServiceImpl implements ScoreService {

    private final RrRepoMapper repoMapper;
    private final RrRepoDailySnapshotMapper snapshotMapper;
    private final RrRepoScoreMapper scoreMapper;
    /** V3 统计表（物化结果）：只在评分收尾时整表重算，别处不写它 */
    private final RrRepoSelectStatMapper selectStatMapper;
    private final RadarProperties props;
    private final ObjectMapper objectMapper;

    /** 已按 order() 排好序的规则链，构造时排一次，不在每次评分里重复排 */
    private final List<ScoreRule> rules;

    /**
     * 手写构造器（不用 @RequiredArgsConstructor）：rules 注入后要排序，
     * 而且要在启动时校验权重之和——启动就报出来，别等到跑完一天才发现总分全被缩放了。
     */
    public ScoreServiceImpl(RrRepoMapper repoMapper,
                            RrRepoDailySnapshotMapper snapshotMapper,
                            RrRepoScoreMapper scoreMapper,
                            RrRepoSelectStatMapper selectStatMapper,
                            RadarProperties props,
                            ObjectMapper objectMapper,
                            List<ScoreRule> rules) {
        this.repoMapper = repoMapper;
        this.snapshotMapper = snapshotMapper;
        this.scoreMapper = scoreMapper;
        this.selectStatMapper = selectStatMapper;
        this.props = props;
        this.objectMapper = objectMapper;
        // Spring 注入 List 的顺序不保证，按 order() 排一次，后面日志和 JSON 明细的顺序就固定了
        this.rules = rules.stream()
                .sorted(Comparator.comparingInt(ScoreRule::order))
                .toList();

        RadarProperties.Score cfg = props.getScore();
        double weightSum = cfg.getHeatWeight() + cfg.getHealthWeight() + cfg.getLearningWeight();
        // 权重和不为 1 时总分会被整体缩放（三个权重都 0.5 时总分最高只有 50），
        // 排名不受影响但绝对值不可比。这里只警告不抛异常：允许临时试权重，但日志里必须留痕
        if (Math.abs(weightSum - 1.0) > 1e-6) {
            log.warn("评分权重之和为 {}，不等于 1，总分绝对值不可跨版本比较（排名仍有效）", weightSum);
        }

        log.info("评分规则加载完成，共 {} 条，执行顺序：{}，权重 热度{}% / 健康{}% / 学习{}%",
                this.rules.size(),
                this.rules.stream().map(r -> r.getClass().getSimpleName()).toList(),
                Math.round(cfg.getHeatWeight() * 100),
                Math.round(cfg.getHealthWeight() * 100),
                Math.round(cfg.getLearningWeight() * 100));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public synchronized ScoreResultVO score(LocalDate date) {
        long start = System.currentTimeMillis();

        // 日期为空就用今天：回放历史数据时传具体日期，日常触发不用传
        LocalDate today = date == null ? LocalDate.now() : date;
        RadarProperties.Score cfg = props.getScore();
        String version = cfg.getRuleVersion();

        List<RrRepo> repos = repoMapper.selectPassedByDate(today);

        ScoreResultVO result = new ScoreResultVO();
        result.setDate(today);
        result.setRuleVersion(version);
        result.setWeights(weightsOf(cfg));

        if (repos.isEmpty()) {
            // 空跑不是异常：可能今天还没采集/清洗，也可能清洗全被拒。返回空结果，别让调用方以为失败了
            log.warn("{} 没有清洗通过的仓库，先跑 M1 采集 + M2 清洗再评分", today);
            result.setCandidateCount(0);
            result.setSelectedCount(0);
            result.setTop(List.of());
            result.setCostMs(System.currentTimeMillis() - start);
            return result;
        }

        Map<Long, RrRepoDailySnapshot> snapshotMap = snapshotMapper.selectByDate(today).stream()
                // 唯一键保证一天一条，这里还是给了 merge 函数：万一历史脏数据有重复，取先到的那条，
                // 不让 toMap 抛 IllegalStateException 把整轮评分搞挂
                .collect(Collectors.toMap(RrRepoDailySnapshot::getRepoId, s -> s, (a, b) -> a));

        // 归一化基准：只统计"当日参与评分的这些仓库"的 7 日增量最大值。
        // 不能拿全表历史最大值——那样某天爆过一个仓库，之后所有日子都按那个天花板算，热度分全被压低
        double maxInc7 = repos.stream()
                .map(r -> snapshotMap.get(r.getId()))
                .filter(Objects::nonNull)
                .mapToInt(s -> s.getStarIncrement7d() == null ? 0 : Math.max(0, s.getStarIncrement7d()))
                .max()
                .orElse(0);
        ScoreBaseline baseline = new ScoreBaseline(maxInc7);

        // ===== 第一阶段：把每一条都算完，只放内存，不写库 =====
        // 为什么要先全算完再写：入选名单取决于全局排名，没算完所有条就不知道前 10 是谁，
        // 边算边写会让"先写进去的"和"后写进去的"入选标记不一致，重跑又得全量回刷
        List<ScoredRepo> scored = new ArrayList<>(repos.size());
        for (RrRepo repo : repos) {
            ScoreContext ctx = new ScoreContext(repo, snapshotMap.get(repo.getId()), today, cfg, baseline);

            // EnumMap 按枚举声明顺序存储、内部是数组，比 HashMap 快且遍历顺序固定（JSON 明细读起来稳定）
            Map<ScoreDimension, DimensionScore> dimensions = new EnumMap<>(ScoreDimension.class);
            for (ScoreRule rule : rules) {
                dimensions.put(rule.dimension(), rule.evaluate(ctx));
            }

            scored.add(assemble(repo, dimensions, cfg));
        }

        // ===== 第二阶段：全序排序 =====
        // 用 ScoreRanker 里的三级比较器，保证同分时也有确定顺序（重跑结果可复现的前提）
        scored.sort(ScoreRanker.ORDER);

        // ===== 第三阶段：先清零当日入选标记，再按名次重写 =====
        int selectCount = Math.min(props.getPipeline().getSelectCount(), scored.size());
        // 必须在写之前清：昨天入选、今天没进候选集的仓库，它的旧记录还挂着 selected=1，
        // 不清就会在前端出现"今天入选但今天没评分"的幽灵数据
        scoreMapper.resetSelected(today, version);

        int selectedCount = 0;
        for (int i = 0; i < scored.size(); i++) {
            // 已排好序，前 selectCount 个就是入选的，不用再二次比较
            boolean selected = i < selectCount;
            if (selected) {
                selectedCount++;
            }
            save(scored.get(i), today, version, selected, baseline);
        }

        // ===== 第四阶段：刷新历史入选统计（V3 统计表） =====
        // 放在同一次事务里：评分落了、统计没刷，前端"历史常客"就会比榜单晚一天。
        // 整表重算而不是只 +1 当天的：今天重跑会把某些仓库挤出前 10，它们的次数必须跟着减，
        // 只有"以 rr_repo_score 为真值整表重灌"才能保证重跑任意多次结果都一样（幂等）。
        int statRows = rebuildSelectStat();

        log.info("{} 评分完成：候选 {} 条，入选 {} 条，规则 {}，基准 maxInc7={}，耗时 {}ms",
                today, repos.size(), selectedCount, version, (long) maxInc7,
                System.currentTimeMillis() - start);
        log.info("历史入选统计已刷新：{} 个仓库有入选记录", statRows);

        result.setCandidateCount(repos.size());
        result.setSelectedCount(selectedCount);
        // 名单摘要只带前 N 个，格式 owner/repo(总分)，方便一眼核对
        result.setTop(scored.stream()
                .limit(selectCount)
                .map(s -> String.format("%s(%.2f)", s.repo().getFullName(), s.total()))
                .toList());
        result.setCostMs(System.currentTimeMillis() - start);
        return result;
    }

    /**
     * 把四个维度合成总分。
     * <p>
     * 公式：总分 = 热度×w1 + 健康×w2 + 学习×w3 − 风险扣分。
     * 最后再裁到 0~100：三个维度都是 0~100，加权后本该在 0~100，
     * 但扣分可能把它压到负数（比如热度 40 但风险扣 40），裁一下保证库里的值有意义。
     */
    private ScoredRepo assemble(RrRepo repo, Map<ScoreDimension, DimensionScore> dimensions,
                                RadarProperties.Score cfg) {
        double total = dimensions.get(ScoreDimension.HEAT).value() * cfg.getHeatWeight()
                + dimensions.get(ScoreDimension.HEALTH).value() * cfg.getHealthWeight()
                + dimensions.get(ScoreDimension.LEARNING).value() * cfg.getLearningWeight()
                - dimensions.get(ScoreDimension.RISK).value();

        double clamped = Math.max(0, Math.min(100, total));
        return new ScoredRepo(repo, dimensions, clamped);
    }

    /**
     * 落一条评分，按唯一键 (repo_id, score_date, score_rule_version) 幂等。
     * <p>
     * 和 M2 一样"先查再插或改"，而不是 REPLACE INTO / ON DUPLICATE KEY：
     * 那种写法会删了再插，id 会变、create_time 会丢，排查"这条记录什么时候第一次算的"就查不到了。
     */
    private void save(ScoredRepo scored, LocalDate date, String version, boolean selected,
                      ScoreBaseline baseline) {
        Long repoId = scored.repo().getId();
        RrRepoScore existing = scoreMapper.selectByRepoDateVersion(repoId, date, version);

        // 复用查出来的实体：createTime 是表默认值，新建时必须留 null 让数据库填，
        // 手工 new 一遍容易漏字段，有就更新是最省事的写法
        RrRepoScore record = existing != null ? existing : new RrRepoScore();
        record.setRepoId(repoId);
        record.setScoreDate(date);
        record.setHeatScore(round2(scored.dimension(ScoreDimension.HEAT).value()));
        record.setHealthScore(round2(scored.dimension(ScoreDimension.HEALTH).value()));
        record.setLearningScore(round2(scored.dimension(ScoreDimension.LEARNING).value()));
        record.setRiskPenalty(round2(scored.dimension(ScoreDimension.RISK).value()));
        record.setTotalScore(round2(scored.total()));
        record.setScoreRuleVersion(version);
        record.setScoreDetail(toDetailJson(scored, baseline));
        // 库里存 0/1，不存 true/false：和 is_fork / passed 保持同一写法
        record.setSelected(selected ? 1 : 0);

        try {
            if (existing == null) {
                scoreMapper.insertSelective(record);
            } else {
                // 这里用 update(record, false) 全字段更新：本表没有"要用 null 覆盖旧值"的字段
                // （每个分项都是非空数值），所以忽略 null 与否等价，选 false 是为了显式写全，
                // 将来加了可空字段时不会因为忽略 null 而出现"改了但没写进去"的灵异现象
                scoreMapper.update(record, false);
            }
        } catch (DuplicateKeyException e) {
            // 并发下两个线程同时插入同一条，唯一键拦住后者。说明别人已经写好了同样的结果，
            // 记一条警告跳过即可，不能让整轮评分失败（前面已经算完的 40 多条不能白算）
            log.warn("{} 的 {} 评分已被并发写入，跳过本条", scored.repo().getFullName(), date);
        }
    }

    /**
     * 把分项明细序列化成 JSON 落 score_detail。
     * <p>
     * 存明细的意义：半年后要回答"这仓库当时为什么 72 分"，不用重跑一遍、也不用翻当时的代码，
     * 库里这一列就写着每个维度多少分、依据是什么、权重多少、归一化基准是多少。
     * 这就是验收标准里"结果可复现"落地的那一列。
     */
    private String toDetailJson(ScoredRepo scored, ScoreBaseline baseline) {
        Map<String, Object> detail = new LinkedHashMap<>();

        // 按枚举声明顺序输出（HEAT→HEALTH→LEARNING→RISK），JSON 可读性比字典序重要
        for (ScoreDimension dimension : ScoreDimension.values()) {
            DimensionScore one = scored.dimension(dimension);
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("value", round2(one.value()).doubleValue());
            item.put("reasons", one.reasons());
            detail.put(dimension.name().toLowerCase(), item);
        }

        detail.put("weights", weightsOf(props.getScore()));
        // 记下本次归一化用的分母：不然"热度 82 分"到底对应多少 star，事后谁也说不清。
        // 基准是全局唯一的，写在每条明细里确实冗余，但换来"单条记录自解释"，比只写进日志可靠得多
        detail.put("baseline", Map.of("maxStarIncrement7d", baseline.maxStarIncrement7d()));

        try {
            return objectMapper.writeValueAsString(detail);
        } catch (JsonProcessingException e) {
            // 序列化自己的 POJO 理论上不会失败，真失败也不能让整轮评分挂掉：
            // 明细丢了不影响分数和排名，记 error 留痕，落库时这一列写 null
            log.error("评分明细序列化失败：{}", scored.repo().getFullName(), e);
            return null;
        }
    }

    @Override
    public List<ScoreItemVO> ranking(LocalDate date, Integer limit) {
        LocalDate target = date == null ? LocalDate.now() : date;
        // limit 不传就用配置的入选数量；传了也不允许超过 100，避免一次拉全表
        int size = limit == null || limit <= 0
                ? props.getPipeline().getSelectCount()
                : Math.min(limit, 100);

        List<ScoreItemVO> list = scoreMapper.selectRanked(target, props.getScore().getRuleVersion(), size);
        // 名次在 Java 里补：SQL 里没有窗口函数（MySQL 8 有 ROW_NUMBER，但这里没必要，
        // 排序已经在 SQL 里做完了，补个序号就是一行 for）
        for (int i = 0; i < list.size(); i++) {
            list.get(i).setRank(i + 1);
        }
        fillStarTrend(list, target);
        return list;
    }

    /** 榜单行的迷你折线只看最近这么多天，和详情页大图的口径一致 */
    private static final int STAR_TREND_DAYS = 30;

    /**
     * 给榜单每行挂上最近 30 天的星标序列。
     * <p>
     * 一次 IN 查询取整屏数据，而不是每行查一次：10 行 10 次往返，本地无感，库在远端就是肉眼可见的慢。
     * 查回来的行已经按 (repo_id, snapshot_date) 升序排好，直接顺序分组即可，不需要再排序。
     * 没有任何快照的仓库给空列表而不是 null：前端 v-if 判长度，null 会让模板里多一层可选链。
     */
    private void fillStarTrend(List<ScoreItemVO> list, LocalDate target) {
        if (list.isEmpty()) {
            return;
        }
        List<Long> repoIds = list.stream().map(ScoreItemVO::getRepoId).toList();
        List<RrRepoDailySnapshot> rows =
                snapshotMapper.selectStarSeries(repoIds, target.minusDays(STAR_TREND_DAYS), target);

        Map<Long, List<StarTrendPointVO>> byRepo = new HashMap<>();
        for (RrRepoDailySnapshot row : rows) {
            byRepo.computeIfAbsent(row.getRepoId(), k -> new ArrayList<>())
                    .add(new StarTrendPointVO(row.getSnapshotDate(), row.getStarCount(), row.getStarIncrement1d()));
        }
        for (ScoreItemVO item : list) {
            item.setStarTrend(byRepo.getOrDefault(item.getRepoId(), List.of()));
        }
    }

    @Override
    public List<SelectStatVO> selectStat(Integer limit) {
        // 默认给 20 条：榜单一天 10 个，20 条大概能看到"最近两三天的常客"，够用又不至于拉全表
        int size = limit == null || limit <= 0 ? 20 : Math.min(limit, 200);
        return selectStatMapper.selectTop(size);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int rebuildSelectStat() {
        // 先全清再重灌：某仓库再没入选过，它的行就不该存在；只更新不删会留下越攒越多的幽灵行
        selectStatMapper.deleteAll();
        return selectStatMapper.rebuildFromScore();
    }

    @Override
    public List<DailyTrendVO> dailyTrend(Integer days) {
        int size = days == null || days <= 0 ? 14 : Math.min(days, 90);
        // SQL 已按日期升序返回全量聚合；这里只截最后 size 天。
        // 评分日目前只有几个，全量查也没压力，等真有几个月数据再把 LIMIT 下推到 SQL
        List<DailyTrendVO> all = scoreMapper.selectDailyTrend(props.getScore().getRuleVersion());
        if (all.size() <= size) {
            return all;
        }
        return new ArrayList<>(all.subList(all.size() - size, all.size()));
    }

    /** 统一保留两位小数，和数据库 DECIMAL(6,2) 对齐，避免 39.999999 这种值写进去后对不上 */
    private BigDecimal round2(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP);
    }

    /** 权重换成 Map 方便序列化/返回，键名和公式里的称呼保持一致，前端直接显示 */
    private Map<String, Double> weightsOf(RadarProperties.Score cfg) {
        Map<String, Double> weights = new LinkedHashMap<>();
        weights.put("heat", cfg.getHeatWeight());
        weights.put("health", cfg.getHealthWeight());
        weights.put("learning", cfg.getLearningWeight());
        return weights;
    }
}