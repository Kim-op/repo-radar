package com.reporadar.modules.feedback.service.impl;

import com.reporadar.common.exception.BusinessException;
import com.reporadar.common.exception.ErrorCode;
import com.reporadar.modules.feedback.mapper.FeedbackMapper;
import com.reporadar.modules.feedback.service.FeedbackService;
import com.reporadar.modules.feedback.vo.FeedbackStateVO;
import com.reporadar.modules.feedback.vo.FeedbackSummaryVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * @author : Cammy.Wu
 * Description : 
 */

/**
 * 反馈服务实现（M7）。
 * <p>
 * 所有方法都是"两三条 SQL 拼一个 VO"，没有编排逻辑，也没有异步任务。
 * 唯一的业务判断是：类型必须在白名单里、切换不能撞唯一键。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FeedbackServiceImpl implements FeedbackService {
    /**
     * 本地单人版的用户标识。
     * <p>
     * 为什么不从请求头/参数拿：这一期没有登录体系，参数传什么就能冒充什么；
     * 写死一个常量反而让唯一键真正生效。真加登录时改这一行 + 从上下文取即可。
     */
    private static final String LOCAL_USER = "local";

    /**
     * 四种反馈类型的白名单 + 中文标签。
     * <p>
     * LinkedHashMap 而不是 Map.of：Map.of 的迭代顺序不保证，前端按钮顺序会乱跳。
     */
    private static final Map<String, String> TYPES = new LinkedHashMap<>();

    static {
        TYPES.put("READ", "读过");
        TYPES.put("FAVORITE", "收藏");
        TYPES.put("READ_LATER", "稍后读");
        TYPES.put("NOT_INTERESTED", "不感兴趣");
    }

    private final FeedbackMapper feedbackMapper;

    @Override
    public FeedbackStateVO toggle(Long repoId, Long articleId, String feedbackType) {
        if (repoId == null) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "repoId 不能为空");
        }
        String type = feedbackType == null ? "" : feedbackType.trim().toUpperCase();
        if (!TYPES.containsKey(type)) {
            // 白名单外直接拒：否则库里的 feedback_type 会慢慢长出一堆拼写变体
            throw new BusinessException(ErrorCode.PARAM_ERROR, "未知的反馈类型：" + feedbackType);
        }

        if (feedbackMapper.countOne(LOCAL_USER, repoId, type) > 0) {
            // 已有 → 取消（再点一次就是取消，符合"收藏/稍后读"的直觉）
            feedbackMapper.deleteFeedback(LOCAL_USER, repoId, type);
            if ("READ".equals(type)) {
                // 「读过」多一步：手动取消必须留痕。否则下次再打开详情页，
                // 自动判定又会把 READ 写回来，用户会觉得按钮没用
                feedbackMapper.insertReadOptOut(LOCAL_USER, repoId);
                log.info("手动取消读过并记入 opt-out：{}", repoId);
            }
            log.info("取消反馈 {} {} @{}", type, repoId, LOCAL_USER);
        } else {
            feedbackMapper.insertFeedback(LOCAL_USER, articleId, repoId, type, LocalDate.now());
            if ("READ".equals(type)) {
                // 手动点「读过」= 用户自己要的，把 opt-out 撤掉，以后自动判定也照常工作
                feedbackMapper.deleteReadOptOut(LOCAL_USER, repoId);
            }
            log.info("新增反馈 {} {} @{}", type, repoId, LOCAL_USER);
        }
        return state(repoId);
    }

    @Override
    public FeedbackStateVO autoRead(Long repoId, Long articleId) {
        if (repoId == null) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "repoId 不能为空");
        }
        // 用户明确取消过 → 尊重否定，什么都不写
        if (feedbackMapper.countReadOptOut(LOCAL_USER, repoId) > 0) {
            log.debug("自动读过跳过 repoId={}：用户手动取消过", repoId);
            return state(repoId);
        }
        // 已经有一条（无论手点还是自动）→ 不重复写，直接回状态
        if (feedbackMapper.countOne(LOCAL_USER, repoId, "READ") > 0) {
            return state(repoId);
        }
        int rows = feedbackMapper.insertAutoRead(LOCAL_USER, articleId, repoId, LocalDate.now());
        log.info("自动记读过 repoId={}，INSERT 命中 {} 行", repoId, rows);
        return state(repoId);
    }

    @Override
    public FeedbackStateVO state(Long repoId) {
        FeedbackStateVO vo = new FeedbackStateVO();
        vo.setRepoId(repoId);
        vo.setTypes(feedbackMapper.selectTypes(LOCAL_USER, repoId));
        Integer auto = feedbackMapper.selectReadAuto(LOCAL_USER, repoId);
        vo.setReadAuto(auto != null && auto == 1);
        return vo;
    }

    @Override
    public FeedbackSummaryVO summary(LocalDate date) {
        LocalDate target = date == null ? LocalDate.now() : date;

        FeedbackSummaryVO vo = new FeedbackSummaryVO();
        vo.setDate(target);
        vo.setLabels(TYPES);

        Map<String, Integer> byType = new LinkedHashMap<>();
        int total = 0;
        for (FeedbackMapper.TypeCount row : feedbackMapper.countByType(target)) {
            int cnt = row.getCnt() == null ? 0 : row.getCnt();
            byType.put(row.getFeedbackType(), cnt);
            total += cnt;
        }
        vo.setByType(byType);
        vo.setTotal(total);
        // 自动判定的「读过」单独报：它每天能写几十条，混进 total 会把"今日反馈"变成
        // "今天点开过多少项目"，后台看这个数会以为埋点坏了
        vo.setAutoRead(feedbackMapper.countAutoRead(target));

        List<FeedbackSummaryVO.RepoCountVO> notInterested = feedbackMapper.notInterestedTop(target, 10)
                .stream()
                .map(this::toCountVO)
                .toList();
        vo.setNotInterested(notInterested);
        return vo;
    }

    @Override
    public FeedbackSummaryVO exclusions() {
        FeedbackSummaryVO vo = new FeedbackSummaryVO();
        vo.setDate(LocalDate.now());
        vo.setLabels(TYPES);
        List<FeedbackSummaryVO.RepoCountVO> list = feedbackMapper.selectExclusions(LOCAL_USER)
                .stream()
                .map(this::toCountVO)
                .toList();
        vo.setNotInterested(list);
        vo.setTotal(list.size());
        vo.setByType(Map.of("NOT_INTERESTED", list.size()));
        return vo;
    }

    private FeedbackSummaryVO.RepoCountVO toCountVO(FeedbackMapper.RepoCount row) {
        FeedbackSummaryVO.RepoCountVO vo = new FeedbackSummaryVO.RepoCountVO();
        vo.setRepoId(row.getRepoId());
        vo.setRepoFullName(row.getRepoFullName());
        vo.setCnt(row.getCnt());
        return vo;
    }
}
