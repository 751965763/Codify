<script setup lang="ts">
/**
 * 轻量 SVG 折线图（无第三方依赖）：用于作业提交趋势，支持多条序列与空数据。
 */
import { computed } from 'vue';

const props = withDefaults(
  defineProps<{
    emptyText?: string;
    height?: number;
    labels: string[];
    series: Array<{ color: string; data: number[]; name: string }>;
    unit?: string;
  }>(),
  { emptyText: '当前范围内暂无提交数据', height: 240, unit: '' },
);

const width = 960;
const padding = { bottom: 30, left: 40, right: 18, top: 34 };

const plotWidth = computed(() => width - padding.left - padding.right);
const plotHeight = computed(() => props.height - padding.top - padding.bottom);

const hasData = computed(
  () =>
    props.labels.length > 0 &&
    props.series.some((item) => item.data.some((value) => value > 0)),
);

const maxValue = computed(() =>
  Math.max(1, ...props.series.flatMap((item) => item.data)),
);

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
      label: Number.isInteger(value) ? String(value) : value.toFixed(1),
      y: padding.top + plotHeight.value - (value / axisMax.value) * plotHeight.value,
    };
  }),
);

const xAxisLabels = computed(() => {
  const count = props.labels.length;
  if (count === 0) return [];
  const stride = Math.max(1, Math.ceil(count / 8));
  return props.labels.map((label, index) => ({
    label,
    show: index % stride === 0 || index === count - 1,
    x: padding.left + (count === 1 ? plotWidth.value / 2 : (plotWidth.value / (count - 1)) * index),
  }));
});

const lines = computed(() =>
  props.series.map((item) => {
    const count = item.data.length;
    const points = item.data.map((value, index) => ({
      x: padding.left + (count === 1 ? plotWidth.value / 2 : (plotWidth.value / (count - 1)) * index),
      y: padding.top + plotHeight.value - (value / axisMax.value) * plotHeight.value,
      value,
    }));
    return {
      ...item,
      path: points.map((point) => `${point.x},${point.y}`).join(' '),
      points,
    };
  }),
);
</script>

<template>
  <div v-if="!hasData" class="py-14">
    <div class="text-center text-xs text-[hsl(var(--codify-muted))]">
      {{ emptyText }}
    </div>
  </div>
  <div v-else>
    <div class="mb-2 flex flex-wrap items-center gap-4 text-xs">
      <span v-for="item in series" :key="item.name" class="flex items-center gap-1.5">
        <i
          class="inline-block h-2 w-2 rounded-full"
          :style="{ backgroundColor: item.color }"
        />
        <span>{{ item.name }}</span>
      </span>
    </div>
    <svg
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

      <g v-for="line in lines" :key="line.name">
        <polyline
          :points="line.path"
          fill="none"
          :stroke="line.color"
          stroke-width="2"
          stroke-linejoin="round"
        />
        <circle
          v-for="(point, index) in line.points"
          :key="`pt-${index}`"
          :cx="point.x"
          :cy="point.y"
          r="2.5"
          :fill="line.color"
        >
          <title>{{ labels[index] }}：{{ point.value }}{{ unit }}</title>
        </circle>
      </g>

      <text
        v-for="(item, index) in xAxisLabels"
        v-show="item.show"
        :key="`x-${index}`"
        :x="item.x"
        :y="height - 10"
        text-anchor="middle"
        font-size="10"
        fill="hsl(var(--codify-muted))"
      >
        {{ item.label }}
      </text>
    </svg>
  </div>
</template>
