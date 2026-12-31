<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { confirmState, settleConfirm } from '../utils/confirmDialog'

/**
 * 站内确认弹窗（替代 window.confirm）。
 * 与全站材质一致：奶白玻璃卡 + 一圈白色内高光 + 两个按钮（取消是白底细线，确定是青蓝；
 * danger 场景确定键换成洋红）。不写解释句，只放"做什么"和后果。
 */
const card = ref(null)

const toneClass = computed(() => (confirmState.danger ? 'is-danger' : ''))

function onKeydown(e) {
  if (!confirmState.visible) return
  if (e.key === 'Escape') {
    e.preventDefault()
    settleConfirm(false)
  } else if (e.key === 'Enter') {
    e.preventDefault()
    settleConfirm(true)
  }
}

watch(
  () => confirmState.visible,
  async (open) => {
    if (!open) return
    // 焦点落在卡片上而不是确定键上：
    // 确定键拿到焦点会立刻亮出 :focus-visible 的描边，弹窗一出现就顶一圈青蓝，太吵；
    // 焦点在卡片上时键盘照样能回车确定、Esc 取消（全局 keydown 兜着），读屏也能把整段读出来。
    await nextTick()
    card.value?.focus?.()
  },
)

onMounted(() => window.addEventListener('keydown', onKeydown))
onBeforeUnmount(() => window.removeEventListener('keydown', onKeydown))
</script>

<template>
  <Teleport to="body">
    <div
      v-if="confirmState.visible"
      class="rrc-mask"
      @click.self="settleConfirm(false)"
    >
        <div
          ref="card"
          class="rrc-card"
          :class="toneClass"
          role="alertdialog"
          aria-modal="true"
          tabindex="-1"
          :aria-label="confirmState.title"
        >
          <span class="rrc-kicker">{{ confirmState.title }}</span>
          <p class="rrc-msg">{{ confirmState.message }}</p>

          <div class="rrc-acts">
            <button class="rrc-btn rrc-btn--ghost" @click="settleConfirm(false)">
              {{ confirmState.cancelText }}
            </button>
            <button ref="okBtn" class="rrc-btn rrc-btn--ok" @click="settleConfirm(true)">
              {{ confirmState.confirmText }}
            </button>
          </div>
        </div>
      </div>
  </Teleport>
</template>

<style scoped>
.rrc-mask {
  position: fixed;
  inset: 0;
  z-index: 3000;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 24px;
  /* 只压暗一点点：整站是浅色雾感，压太黑会把底下的纸感全吃掉。
     这里刻意不用 backdrop-filter：遮罩和卡片都是"浮层 + 毛玻璃"时，
     Chromium 会把带 backdrop-filter 的子层单独合成，实测弹窗会整个消失成一片空白，
     所以遮罩只用纯色压暗，模糊交给卡片自身的高不透明度。 */
  background: rgba(58, 45, 38, 0.15);
}

.rrc-card {
  width: min(430px, 100%);
  padding: 22px 24px 18px;
  border-radius: var(--ios-r-lg, 20px);
  border: 1px solid rgba(255, 255, 255, 0.8);
  /* 弹窗要读得清：白底给到 0.96，只留一点雾感，不跟随站点卡片的 0.62 */
  background: rgba(255, 253, 250, 0.96);
  box-shadow:
    var(--glass-inner, inset 0 1px 0 rgba(255, 255, 255, 0.92)),
    0 24px 60px rgba(84, 62, 48, 0.22),
    0 2px 8px rgba(84, 62, 48, 0.1);
  outline: none;
}

.rrc-kicker {
  display: block;
  font-size: 12px;
  line-height: 16px;
  font-weight: 700;
  letter-spacing: 0.04em;
  color: var(--ink-3);
}

.rrc-msg {
  margin: 8px 0 0;
  font-size: 15px;
  line-height: 23px;
  font-weight: 600;
  color: var(--ink);
  word-break: break-word;
}

.rrc-acts {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
  margin-top: 20px;
}

.rrc-btn {
  height: 34px;
  padding: 0 18px;
  border-radius: var(--ios-r-pill, 999px);
  font-size: 13.5px;
  font-weight: 600;
  cursor: pointer;
  transition:
    transform 0.18s cubic-bezier(0.34, 1.4, 0.64, 1),
    background 0.18s ease,
    box-shadow 0.18s ease;
}

.rrc-btn:hover {
  transform: translateY(-1px);
}

.rrc-btn:active {
  transform: translateY(0) scale(0.98);
}

.rrc-btn--ghost {
  color: var(--ink-2);
  background: rgba(255, 255, 255, 0.72);
  border: 1px solid var(--line-strong);
}

.rrc-btn--ghost:hover {
  color: var(--ink);
  background: #fff;
}

/* 确定键：默认青蓝（普通操作），danger 场景换洋红（移出/下架这类会丢东西的） */
.rrc-btn--ok {
  color: #fff;
  border: 1px solid transparent;
  background: linear-gradient(135deg, var(--cyan, #2db6d6), var(--cyan-deep, #1a90b2));
  box-shadow: 0 6px 16px rgba(45, 182, 214, 0.28);
}

.rrc-card.is-danger .rrc-btn--ok {
  background: linear-gradient(135deg, #e8648f, #cf2f70);
  box-shadow: 0 6px 16px rgba(212, 38, 111, 0.22);
}

.rrc-btn:focus-visible {
  outline: 2px solid var(--cyan, #2db6d6);
  outline-offset: 2px;
}

/* 刻意不给浮层做进场动画：
   本轮实测发现，只要给这层挂 <Transition> 的 enter-from 或 CSS animation（fill 从 opacity:0 起），
   在"动画时间轴不推进"的运行环境里（document.timeline.currentTime 恒为 0）元素会永远停在第一帧，
   结果就是焦点、读屏、命中测试全都正常，但肉眼什么都看不见的"幽灵弹窗"。
   确认框本来就要快，直接出现最稳，宁可少一点动效也不要看不见。 */
@media (prefers-reduced-motion: reduce) {
  .rrc-card {
    transition: none;
  }
}
</style>
