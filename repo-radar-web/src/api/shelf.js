import request from './request'

// 书架整页：enabled=false 表示后端把书架功能关掉了（radar.shelf.enabled），前端隐藏入口
export const getShelf = () => request.get('/shelf')

// 置顶 / 取消置顶：显式传目标状态，幂等（不传翻转，弱网下重试不会反向）
export const pinShelfItem = (repoId, pinned) => request.post('/shelf/pin', { repoId, pinned })

// 从书架移走一项：只删这一类标记，不动这个仓库的其它标记
export const removeShelfItem = (repoId, type) =>
  request.delete('/shelf/item', { params: { repoId, type } })
