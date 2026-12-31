import request from './request'

// 有已发布内容的日期列表（倒序），顶部日期切换器用
export const getDates = () => request.get('/feed/dates')

// 某一期的推文内容；date 不传 = 最新一期，未发布时返回 items=[] + emptyReason
export const getDaily = (date) => request.get('/feed/daily', { params: { date } })

// 项目详情：仓库信息 + 当期卡片 + 排障案例（含证据）
export const getRepoDetail = (repoId, date) => request.get(`/feed/repo/${repoId}`, { params: { date } })
