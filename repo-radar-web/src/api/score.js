import request from './request'

// 触发某一天的评分重跑（POST /api/score/run?date=）
export const runScore = (date) => request.post('/score/run', null, { params: { date } })

// 读某一天的榜单（GET /api/score/ranking?date=&limit=）
export const getRanking = (date, limit = 20) => request.get('/score/ranking', { params: { date, limit } })

// 读历史入选榜（GET /api/score/select-stat?limit=），按累计入选次数排
export const getSelectStat = (limit = 20) => request.get('/score/select-stat', { params: { limit } })

// 每日评分趋势（GET /api/score/daily-trend?days=），首页柱状图
export const getDailyTrend = (days = 14) => request.get('/score/daily-trend', { params: { days } })
