import request from './request'

// 刊期列表（倒序，带通过/待审/驳回计数）
export const getIssues = (limit = 10) => request.get('/admin/issues', { params: { limit } })

// 刊期明细：项目行 + 是否可发布 + 不可发布原因
export const getIssueDetail = (issueId) => request.get(`/admin/issues/${issueId}`)

// 发布 / 下架（后端幂等，前端可以放心连点）
export const publishIssue = (issueId) => request.post(`/admin/issues/${issueId}/publish`)
export const unpublishIssue = (issueId) => request.post(`/admin/issues/${issueId}/unpublish`)

// 单卡审核：decision = 'PASS' | 'REJECT'，驳回必须带原因
export const reviewArticle = (articleId, decision, rejectReason) =>
  request.post(`/admin/articles/${articleId}/review`, { decision, rejectReason })

// 重新生成某张卡（只跑这一个仓库，几秒）
export const regenerateItem = (itemId) => request.post(`/admin/items/${itemId}/regenerate`)
