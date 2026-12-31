import { reactive } from 'vue'

/**
 * 站内确认弹窗的"控制器"。
 *
 * 为什么要自己写而不用 window.confirm：原生框是浏览器皮肤（灰底、系统字体、按钮是系统的），
 * 和本站的奶白 + 玻璃拟态完全不搭，弹出时像直接从另一个应用里冒出来的。
 *
 * 用法：
 *   const ok = await confirmAction('把 xxx 移出书架？', { confirmText: '移出', danger: true })
 *   if (!ok) return
 */
export const confirmState = reactive({
  visible: false,
  title: '',
  message: '',
  confirmText: '确定',
  cancelText: '取消',
  danger: false,
  // 内部用：当前这条确认的 resolve，不参与渲染
  _resolve: null,
})

export function confirmAction(message, options = {}) {
  const {
    title = '确认操作',
    confirmText = '确定',
    cancelText = '取消',
    danger = false,
  } = options

  // 同一时刻只留一个：上一条还没答完就来了新的，上一条按"取消"收尾，
  // 否则那个 await 会永远挂着，调用方一直停在半路。
  if (confirmState.visible && confirmState._resolve) {
    const stale = confirmState._resolve
    confirmState._resolve = null
    stale(false)
  }

  confirmState.visible = true
  confirmState.title = title
  confirmState.message = message
  confirmState.confirmText = confirmText
  confirmState.cancelText = cancelText
  confirmState.danger = danger

  return new Promise((resolve) => {
    confirmState._resolve = resolve
  })
}

/** 由弹窗组件调用：ok=true 确认，false 取消 */
export function settleConfirm(ok) {
  if (!confirmState.visible) return
  const resolve = confirmState._resolve
  confirmState.visible = false
  confirmState._resolve = null
  if (resolve) resolve(!!ok)
}
