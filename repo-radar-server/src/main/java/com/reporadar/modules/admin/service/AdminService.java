package com.reporadar.modules.admin.service;

import com.reporadar.modules.admin.vo.AdminIssueDetailVO;
import com.reporadar.modules.admin.vo.AdminIssueVO;
import com.reporadar.modules.admin.vo.AdminItemVO;
import com.reporadar.modules.admin.vo.ReviewResultVO;

import java.util.List;

/**
 * 审核后台服务（M8）。
 * <p>
 * 这个模块是整个系统里唯一会改"内容可见性"的地方：
 * publish / unpublish 改刊期状态，review 改单卡状态，regenerate 让模型重写一张卡。
 * 其它模块（M1~M6）对它只有"读"的关系，所以权限模型很粗暴——后台默认只有本机能访问，
 * 真上线才需要加登录（这一期不做，文档里写清楚边界）。
 */
public interface AdminService {

    /** 刊期列表，按日期倒序，默认取最近 10 期 */
    List<AdminIssueVO> issues(int limit);

    /** 刊期明细：项目行 + 是否可发布 + 不可发布的原因 */
    AdminIssueDetailVO issueDetail(Long issueId);

    /** 发布：把 DRAFT 刊期置为 PUBLISHED，并给已通过的卡片补发布时间 */
    AdminIssueDetailVO publish(Long issueId);

    /** 下架：退回 DRAFT，清空发布时间；已发布的卡片发布时间一并清空 */
    AdminIssueDetailVO unpublish(Long issueId);

    /**
     * 单卡审核。
     *
     * @param articleId   卡片 ID
     * @param decision    PASS / REJECT（也接受 APPROVED / REJECTED）
     * @param rejectReason 驳回原因，decision=REJECT 时必填
     */
    ReviewResultVO review(Long articleId, String decision, String rejectReason);

    /**
     * 重新生成某一张卡（单仓库、单次模型调用，几秒级）。
     *
     * @param itemId 刊期项目 ID
     * @return 重新生成后的这一行（审核状态会回到 PENDING）
     */
    AdminItemVO regenerate(Long itemId);
}