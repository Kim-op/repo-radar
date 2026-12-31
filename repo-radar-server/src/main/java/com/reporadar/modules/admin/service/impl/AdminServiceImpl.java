package com.reporadar.modules.admin.service.impl;

import com.reporadar.common.exception.BusinessException;
import com.reporadar.common.exception.ErrorCode;
import com.reporadar.modules.admin.mapper.AdminMapper;
import com.reporadar.modules.admin.service.AdminService;
import com.reporadar.modules.admin.vo.AdminIssueDetailVO;
import com.reporadar.modules.admin.vo.AdminIssueVO;
import com.reporadar.modules.admin.vo.AdminItemVO;
import com.reporadar.modules.admin.vo.ReviewResultVO;
import com.reporadar.modules.article.entity.RrDailyIssue;
import com.reporadar.modules.article.entity.RrRepoArticle;
import com.reporadar.modules.article.service.ArticleService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * @author : Cammy.Wu
 * Description : 
 */

/**
 * 审核后台服务实现（M8）。
 * <p>
 * 三个写操作都带 @Transactional：改刊期状态和改卡片发布时间必须一起成功或一起失败，
 * 否则会出现"刊期显示已发布、卡片 published_at 还是 NULL"这种半截状态。
 * <p>
 * 幂等策略：重复发布 / 重复下架都不报错，直接返回当前状态。
 * 运营手快点两下不该看到 500。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminServiceImpl implements AdminService {

    /** 刊期状态：草稿 */
    private static final String DRAFT = "DRAFT";
    /** 刊期状态：已发布 */
    private static final String PUBLISHED = "PUBLISHED";
    /** 卡片状态 */
    private static final String APPROVED = "APPROVED";
    private static final String REJECTED = "REJECTED";

    private final AdminMapper adminMapper;
    private final ArticleService articleService;

    @Override
    public List<AdminIssueVO> issues(int limit) {
        // 上限保护：前端传 1000 也不会一次查穿全表
        int safeLimit = Math.min(Math.max(limit, 1), 50);
        return adminMapper.selectIssues(safeLimit).stream().map(this::toIssueVO).toList();
    }

    @Override
    public AdminIssueDetailVO issueDetail(Long issueId) {
        return buildDetail(requireIssue(issueId));
    }

    @Override
    @Transactional
    public AdminIssueDetailVO publish(Long issueId) {
        RrDailyIssue issue = requireIssue(issueId);

        // 幂等：已经是 PUBLISHED 就直接返回，不重复写时间戳
        if (PUBLISHED.equals(issue.getPublishStatus())) {
            log.info("刊期 {} 已经发布过，直接返回当前状态", issueId);
            return buildDetail(issue);
        }

        int approved = adminMapper.countApprovedArticles(issueId);
        if (approved == 0) {
            // 一张卡都没过审就发布 = 给读者一个空页面，这是必须挡住的状态
            throw new BusinessException(ErrorCode.STATE_NOT_ALLOWED,
                    "这一期还没有通过审核的卡片，先审卡再发布");
        }

        LocalDateTime now = LocalDateTime.now();
        adminMapper.updateIssuePublishStatus(issueId, PUBLISHED, now);
        // 顺手把已通过卡片的发布时间补上：读者侧不读这个字段，但报表/统计要
        adminMapper.stampArticlePublishedAt(issueId, now);
        log.info("刊期 {} 已发布，通过卡片 {} 张", issueId, approved);

        return buildDetail(requireIssue(issueId));
    }

    @Override
    @Transactional
    public AdminIssueDetailVO unpublish(Long issueId) {
        RrDailyIssue issue = requireIssue(issueId);

        if (DRAFT.equals(issue.getPublishStatus())) {
            log.info("刊期 {} 本来就是草稿，幂等返回", issueId);
            return buildDetail(issue);
        }

        adminMapper.updateIssuePublishStatus(issueId, DRAFT, null);
        // 下架要把卡片的发布时间一起清掉，否则"已发布但看不到"的字段会误导后面做统计的人
        adminMapper.clearArticlePublishedAt(issueId);
        log.info("刊期 {} 已下架", issueId);

        return buildDetail(requireIssue(issueId));
    }

    @Override
    @Transactional
    public ReviewResultVO review(Long articleId, String decision, String rejectReason) {
        RrRepoArticle article = adminMapper.selectArticleById(articleId);
        if (article == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "卡片不存在：" + articleId);
        }

        // 允许前端传 PASS/REJECT 或 APPROVED/REJECTED，统一成库里的值：
        // 参数口径放宽一点，前端就不用记两套单词
        String normalized = (decision == null ? "" : decision.trim().toUpperCase());
        boolean pass = "PASS".equals(normalized) || APPROVED.equals(normalized);
        boolean reject = "REJECT".equals(normalized) || REJECTED.equals(normalized);
        if (!pass && !reject) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "decision 只能是 PASS 或 REJECT");
        }

        String reason = null;
        if (reject) {
            reason = rejectReason == null ? "" : rejectReason.trim();
            if (reason.isEmpty()) {
                // 驳回必须给原因：否则重新生成时模型不知道该改哪里
                throw new BusinessException(ErrorCode.PARAM_ERROR, "驳回必须填写原因");
            }
        }

        adminMapper.updateArticleReview(articleId, pass ? APPROVED : REJECTED, reason);

        ReviewResultVO vo = new ReviewResultVO();
        vo.setArticleId(articleId);
        vo.setReviewStatus(pass ? APPROVED : REJECTED);
        vo.setRejectReason(reason);
        log.info("卡片 {} 审核为 {}", articleId, vo.getReviewStatus());
        return vo;
    }

    @Override
    public AdminItemVO regenerate(Long itemId) {
        AdminMapper.ItemRow row = adminMapper.selectItemById(itemId);
        if (row == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "刊期项目不存在：" + itemId);
        }

        // 直接复用 M4 的生成入口：force=true 会重写同一张卡（不会新增第二张），
        // repoId 限定只跑这一个仓库，几秒返回。
        articleService.generate(row.getIssueDate(), true, row.getRepoId());

        // 生成完必须把审核状态打回 PENDING：
        // M4 是"覆盖更新同一行"，不会自己动 review_status，不打回的话
        // 后台会显示"已通过"，而卡片的正文其实已经换成新内容——等于没人审过就发布了。
        AdminMapper.ItemRow fresh = adminMapper.selectIssueItems(row.getIssueId()).stream()
                .filter(it -> itemId.equals(it.getItemId()))
                .findFirst()
                .orElse(row);
        if (fresh.getArticleId() != null) {
            adminMapper.updateArticleReview(fresh.getArticleId(), "PENDING", null);
        }
        // M4 单仓模式会把 item_order 重排成 1，这里还原它原本在当期里的位置
        if (row.getItemOrder() != null) {
            adminMapper.updateItemOrder(itemId, row.getItemOrder());
        }
        log.info("重新生成 item {}（{} @{}），审核状态已重置为 PENDING", itemId,
                row.getRepoFullName(), row.getIssueDate());

        AdminItemVO vo = toItemVO(fresh);
        vo.setReviewStatus("PENDING");
        vo.setRejectReason(null);
        // fresh 是"重排后"的行（order 已被 M4 改成 1），返回给前端时用还原前的序号
        vo.setItemOrder(row.getItemOrder());
        return vo;
    }

    // ------------------------------------------------------------------ 私有

    private RrDailyIssue requireIssue(Long issueId) {
        RrDailyIssue issue = adminMapper.selectIssueById(issueId);
        if (issue == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "刊期不存在：" + issueId);
        }
        return issue;
    }

    /** 刊期 + 项目行 + 可发布判断，三处入口（明细/发布/下架）共用一份拼装逻辑 */
    private AdminIssueDetailVO buildDetail(RrDailyIssue issue) {
        List<AdminMapper.ItemRow> rows = adminMapper.selectIssueItems(issue.getId());

        AdminIssueDetailVO vo = new AdminIssueDetailVO();
        vo.setId(issue.getId());
        vo.setIssueDate(issue.getIssueDate());
        vo.setTitle(issue.getTitle());
        vo.setSubtitle(issue.getSubtitle());
        vo.setPublishStatus(issue.getPublishStatus());
        vo.setPublishedAt(issue.getPublishedAt());
        vo.setItemCount(rows.size());

        int approved = 0;
        int pending = 0;
        int rejected = 0;
        for (AdminMapper.ItemRow row : rows) {
            if (APPROVED.equals(row.getReviewStatus())) {
                approved++;
            } else if (REJECTED.equals(row.getReviewStatus())) {
                rejected++;
            } else {
                pending++;
            }
        }
        vo.setApprovedCount(approved);
        vo.setPendingCount(pending);
        vo.setRejectedCount(rejected);

        boolean published = PUBLISHED.equals(issue.getPublishStatus());
        vo.setPublishable(!published && approved > 0);
        if (published) {
            vo.setBlockReason("这一期已经发布了，要改内容先下架");
        } else if (approved == 0) {
            vo.setBlockReason("没有通过审核的卡片，先审卡再发布");
        }

        vo.setItems(rows.stream().map(this::toItemVO).toList());
        return vo;
    }

    private AdminItemVO toItemVO(AdminMapper.ItemRow row) {
        AdminItemVO item = new AdminItemVO();
        item.setItemId(row.getItemId());
        item.setItemOrder(row.getItemOrder());
        item.setRepoId(row.getRepoId());
        item.setRepoFullName(row.getRepoFullName());
        item.setArticleId(row.getArticleId());
        item.setArticleTitle(row.getArticleTitle());
        item.setLearningLevel(row.getLearningLevel());
        // LEFT JOIN 可能没卡片：没有卡片就没有审核状态，前端显示"缺卡"
        item.setReviewStatus(row.getReviewStatus() == null ? "MISSING" : row.getReviewStatus());
        item.setRejectReason(row.getRejectReason());
        return item;
    }

    private AdminIssueVO toIssueVO(AdminMapper.IssueRow row) {
        AdminIssueVO vo = new AdminIssueVO();
        vo.setId(row.getId());
        vo.setIssueDate(row.getIssueDate());
        vo.setTitle(row.getTitle());
        vo.setPublishStatus(row.getPublishStatus());
        vo.setPublishedAt(row.getPublishedAt());
        vo.setItemCount(row.getItemCount() == null ? 0 : row.getItemCount());
        vo.setApprovedCount(row.getApprovedCount() == null ? 0 : row.getApprovedCount());
        vo.setPendingCount(row.getPendingCount() == null ? 0 : row.getPendingCount());
        vo.setRejectedCount(row.getRejectedCount() == null ? 0 : row.getRejectedCount());
        return vo;
    }
}
