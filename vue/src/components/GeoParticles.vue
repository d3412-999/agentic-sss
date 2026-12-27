<script setup>
import BrandArcs from './BrandArcs.vue'

/**
 * 背景几何粒子：圆点 / 圆环 / 四分之一圆 / 半圆 / 三角 / 圆角方块，
 * 右下角可再叠一组品牌同心弧。
 * 纯装饰，不拦截鼠标；随机参数只在创建时生成一次，之后只靠 CSS 动画漂移。
 */
const props = defineProps({
  count: { type: Number, default: 16 },
  full: { type: Boolean, default: false }, // true 时不避开侧栏
  arcs: { type: Boolean, default: false }, // true 时右下角加品牌同心弧
})

const SHAPES = ['dot', 'ring', 'quarter', 'half', 'tri', 'tile']
const TONES = ['red', 'yellow', 'teal', 'blue']

const items = Array.from({ length: props.count }, (_, i) => ({
  id: i,
  shape: SHAPES[Math.floor(Math.random() * SHAPES.length)],
  tone: TONES[Math.floor(Math.random() * TONES.length)],
  size: 10 + Math.round(Math.random() * 34),
  bw: 0, // 圆环线宽，下面按尺寸算
  left: Math.random() * 100,
  top: 8 + Math.random() * 92,
  opacity: 0.12 + Math.random() * 0.16,
  duration: 16 + Math.random() * 18,
  delay: -Math.random() * 30,
  dx: Math.round((Math.random() - 0.5) * 90),
  dy: -Math.round(20 + Math.random() * 50),
  rotate: Math.round((Math.random() - 0.5) * 90),
}))

/* 圆环线宽跟着尺寸走，小圆环才不会糊成一个点 */
items.forEach((p) => {
  p.bw = Math.max(2, Math.round(p.size * 0.16))
})
</script>

<template>
  <div class="particles" :class="{ 'particles--full': full }" aria-hidden="true">
    <span
      v-for="p in items"
      :key="p.id"
      class="particle"
      :class="[`particle--${p.shape}`, `tone-${p.tone}`]"
      :style="{
        left: p.left + '%',
        top: p.top + '%',
        width: p.size + 'px',
        height: p.size + 'px',
        opacity: p.opacity,
        '--dur': p.duration + 's',
        '--delay': p.delay + 's',
        '--dx': p.dx + 'px',
        '--dy': p.dy + 'px',
        '--rot': p.rotate + 'deg',
        '--bw': p.bw + 'px',
      }"
    />
    <BrandArcs v-if="arcs" class="particles__arcs" :size="760" />
  </div>
</template>
