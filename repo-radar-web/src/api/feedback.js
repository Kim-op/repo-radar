import request from './request'

// 切换一个反馈：同一类型再点一次是取消；返回该仓库的全部反馈类型
export const toggleFeedback = (repoId, articleId, feedbackType) =>
  request.post('/feedback', { repoId, articleId, feedbackType })

// 某仓库当前的反馈状态（按钮选中态）
export const getFeedbackState = (repoId) => request.get(`/feedback/repo/${repoId}`)

// 某天反馈概览（后台概览卡）
export const getFeedbackSummary = (date) => request.get('/feedback/summary', { params: { date } })

// 不感兴趣排除名单（闭环出口）
export const getExclusions = () => request.get('/feedback/exclusions')
