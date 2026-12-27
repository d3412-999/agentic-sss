<script setup>
/**
 * 品牌同心弧图形：登录页插画的同一组弧线，只留线圈本身，不带底色和底纹。
 * 整组绕圆心缓慢旋转（和登录页同一套节奏），颜色跟随主题变量。
 */
defineProps({
  size: { type: Number, default: 460 },
})
</script>

<template>
  <div class="arcs" :style="{ width: size + 'px', height: size + 'px' }" aria-hidden="true">
    <svg viewBox="0 0 560 560" fill="none">
      <path d="M88.5 440.7A250 250 0 0 1 365.5 45.1" stroke="var(--red)" stroke-width="20" stroke-linecap="round" />
      <path d="M261.3 493.2A214 214 0 0 1 104.7 157.3" stroke="var(--arc-light, var(--cream))" stroke-width="20" stroke-linecap="round" />
      <path d="M455.3 310.9A178 178 0 0 1 143.6 394.4" stroke="var(--blue)" stroke-width="20" stroke-linecap="round" />
      <path d="M140.2 255.3A142 142 0 0 1 388.8 188.7" stroke="var(--teal)" stroke-width="20" stroke-linecap="round" />
      <path d="M333 188.2A106 106 0 0 1 333 371.8" stroke="var(--yellow)" stroke-width="20" stroke-linecap="round" />
      <path d="M211.1 292.2A70 70 0 0 1 303.9 214.2" stroke="var(--red)" stroke-width="20" stroke-linecap="round" />
      <circle cx="280" cy="280" r="32" stroke="var(--arc-light, var(--cream))" stroke-width="14" />
      <circle cx="280" cy="280" r="9" fill="var(--yellow)" />
    </svg>
  </div>
</template>
