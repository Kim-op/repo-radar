import request from './request'

// 一键出刊：同步跑完整条链（M1→M8），正常 1~5 分钟，所以这里把超时关掉（timeout: 0）
// 用默认 15s 会在 20 秒时抛 timeout，而服务端其实还在跑——那种"报错了却成功了"最误导人
export const runPipeline = (date, force = false) =>
  request.post('/pipeline/run', null, { params: { date, force }, timeout: 0 })

// 最近一次整链状态（内存快照，后端重启就没了，真值看刊期列表的发布状态）
export const getPipelineStatus = () => request.get('/pipeline/status')
