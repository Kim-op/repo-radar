import request from './request'

// 触发某一天的评分重跑（POST /api/score/run?date=）
export const runScore = (date) => request.post('/score/run', null, { params: { date } })

// 读某一天的榜单（GET /api/score/ranking?date=&limit=）
export const getRanking = (date, limit = 20) => request.get('/score/ranking', { params: { date, limit } })
