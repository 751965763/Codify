<script setup lang="ts">
/**
 * 轻量 SVG 柱状图（无第三方依赖）：适用于章节完成率、分数分布等少量分类。
 * 数据全部由父组件按已选课程/班级/时间范围算好，本组件只负责绘制。
 */
import { computed } from 'vue';

const props = withDefaults(
  defineProps<{
    color?: string;
    emptyText?: string;
    height?: number;
    items: Array<{ hint?: string; label: string; value: number }>;
    unit?: string;
  }>(),
  {
    color: 'hsl(var(--codify-primary))',
    emptyText: '暂无数据',
    height: 220,
    unit: '',
  },
);

const width = 560;
const padding = { bottom: 38, left: 40, right: 14, top: 18 };

const plotWidth = computed(() => width - padding.left - padding.right);
const plotHeight = computed(() => props.height - padding.top - padding.bottom);

const maxValue = computed(() =>
  Math.max(1, ...props.items.map((item) => item.value)),
);

/** 4 段刻度的“好看”上限：按 max/4 取 1/2/5×10^n 的整齐步长。 */
const axisMax = computed(() => {
  const rough = maxValue.value / 4;
  const magnitude = 10 ** Math.floor(Math.log10(Math.max(rough, 1)));
  const step = Math.ceil(rough / magnitude) * magnitude;
  return Math.max(step * 4, 1);
});

const ticks = computed(() =>
  Array.from({ length: 5 }, (_, index) => {
    const value = (axisMax.value / 4) * index;
    return {
      label: formatTick(value),
      y: padding.top + plotHeight.value - (value / axisMax.value) * plotHeight.value,
    };
  }),
);

const bars = computed(() => {
  const count = props.items.length;
  if (count === 0) return [];
  const slot = plotWidth.value / count;
  const barWidth = Math.min(44, slot * 0.54);
  return props.items.map((item, index) => {
    const ratio = Math.min(1, item.value / axisMax.value);
    const barHeight = Math.max(item.value > 0 ? 3 : 0, ratio * plotHeight.value);
    const x = padding.left + slot * index + (slot - barWidth) / 2;
    return {
      ...item,
      barHeight,
      barWidth,
      label: shorten(item.label),
      valueLabel: item.value,
      x,
      y: padding.top + plotHeight.value - barHeight,
      labelX: padding.left + slot * index + slot / 2,
    };
  });
});

function shorten(text: string) {
  return text.length > 7 ? `${text.slice(0, 6)}…` : text;
}

function formatTick(value: number) {
  if (value >= 100) return String(Math.round(value));
  if (Number.isInteger(value)) return String(value);
  return value.toFixed(1);
}
</script>

<template>
  <div v-if="items.length === 0" class="py-10">
    <slot name="empty">
      <div class="text-center text-xs text-[hsl(var(--codify-muted))]">
        {{ emptyText }}
      </div>
    </slot>
  </div>
  <svg
    v-else
    :viewBox="`0 0 ${width} ${height}`"
    class="w-full"
    :style="{ height: `${height}px` }"
    role="img"
  >
    <line
      v-for="tick in ticks"
      :key="`grid-${tick.label}`"
      :x1="padding.left"
      :x2="width - padding.right"
      :y1="tick.y"
      :y2="tick.y"
      stroke="hsl(var(--codify-border))"
      stroke-width="1"
    />
    <text
      v-for="tick in ticks"
      :key="`tick-${tick.label}`"
      :x="padding.left - 8"
      :y="tick.y + 4"
      text-anchor="end"
      font-size="10"
      fill="hsl(var(--codify-muted))"
    >
      {{ tick.label }}
    </text>

    <g v-for="bar in bars" :key="`bar-${bar.label}`">
      <rect
        :x="bar.x"
        :y="bar.y"
        :width="bar.barWidth"
        :height="bar.barHeight"
        rx="4"
        :fill="color"
        fill-opacity="0.9"
      >
        <title>{{ bar.hint || bar.label }}：{{ bar.value }}{{ unit }}</title>
      </rect>
      <text
        v-if="bar.value > 0"
        :x="bar.labelX"
        :y="bar.y - 6"
        text-anchor="middle"
        font-size="10"
        fill="hsl(var(--codify-foreground))"
      >
        {{ bar.valueLabel }}
      </text>
      <text
        :x="bar.labelX"
        :y="height - 20"
        text-anchor="middle"
        font-size="10"
        fill="hsl(var(--codify-muted))"
      >
        {{ bar.label }}
      </text>
    </g>
  </svg>
</template>
