/**
 * 主题（几何色块风格）：
 * - cream：云白底 + 中性墨色侧栏，克莱因蓝与番茄红点缀（默认）
 * - amber：明黄底，高饱和，演示时更醒目
 * - navy ：藏青深色，夜间使用
 *
 * 选择保存在 localStorage，刷新后保持。
 */
import { reactive, watchEffect } from 'vue'

const KEY = 'sss.theme.v3'
const VALID = new Set(['cream', 'amber', 'navy'])

export const THEMES = [
  { key: 'cream', label: '米白', icon: 'sun', hint: '云白底 + 墨色侧栏，日常默认' },
  { key: 'amber', label: '明黄', icon: 'spark', hint: '明黄底，汇报演示时更醒目' },
  { key: 'navy', label: '藏青', icon: 'moon', hint: '深色夜间模式' },
]

const META_COLORS = {
  cream: '#f0eee9',
  amber: '#f5b83d',
  navy: '#131a2e',
}

const saved = localStorage.getItem(KEY)

export const theme = reactive({
  mode: VALID.has(saved) ? saved : 'cream',
})

export function themeName(mode = theme.mode) {
  return THEMES.find((item) => item.key === mode)?.label || mode
}

export function nextThemeMode(mode = theme.mode) {
  const index = THEMES.findIndex((item) => item.key === mode)
  return THEMES[(index + 1) % THEMES.length].key
}

export function setTheme(mode) {
  if (VALID.has(mode)) theme.mode = mode
}

export function toggleTheme() {
  setTheme(nextThemeMode())
}

watchEffect(() => {
  const mode = theme.mode
  document.documentElement.dataset.theme = mode
  document.documentElement.style.colorScheme = mode === 'navy' ? 'dark' : 'light'
  localStorage.setItem(KEY, mode)

  const meta = document.querySelector('meta[name="theme-color"]')
  if (meta) meta.setAttribute('content', META_COLORS[mode] || META_COLORS.cream)
})
