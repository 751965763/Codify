<script setup lang="ts">
defineOptions({ name: 'TeacherStats' });

import { computed, onMounted, ref } from 'vue';

import {
  NAlert,
  NButton,
  NCard,
  NEmpty,
  NRadioButton,
  NRadioGroup,
  NSelect,
  NSpin,
  NTag,
} from 'naive-ui';

import { courseApi, type CourseApi } from '#/api/codify/course';
import {
  teacherStatsApi,
  type TeacherStatsApi,
} from '#/api/codify/teacher-stats';

import BarChart from './components/BarChart.vue';
import LineChart from './components/LineChart.vue';

const courses = ref<CourseApi.CourseDTO[]>([]);
const classes = ref<TeacherStatsApi.ClassOption[]>([]);
const courseId = ref<null | number>(null);
const classId = ref<null | number>(null);
const range = ref('30d');
const loading = ref(false);
const summary = ref<TeacherStatsApi.Summary | null>(null);
const loadError = ref('');
let summaryRequestId = 0;

const courseOptions = computed(() =>
  courses.value.map((course) => ({
    label: course.name,
    value: course.id,
  })),
);

const classOptions = computed(() => [
  { label: '全部班级', value: 0 as const },
  ...classes.value.map((item) => ({ label: item.name, value: item.id })),
]);

const rangeOptions = [
  { label: '近 7 天', value: '7d' },
  { label: '近 30 天', value: '30d' },
  { label: '本学期', value: 'term' },
  { label: '全部时间', value: 'all' },
];

const rangeLabel = computed(
  () => rangeOptions.find((item) => item.value === range.value)?.label ?? '',
);

const metrics = computed(() => [
  {
    label: '选课学生',
    value: summary.value?.overview.studentCount ?? 0,
    suffix: '人',
    hint: '当前班级范围内',
  },
  {
    label: '活跃学生',
    value: summary.value?.overview.activeCount ?? 0,
    suffix: '人',
    hint: '时间段内有学习行为',
  },
  {
    label: '人均作业提交',
    value: summary.value?.practice.avgSubmissions ?? 0,
    suffix: '次',
    hint: '按选课学生均摊',
  },
  {
    label: '迟交提交',
    value: summary.value?.practice.lateCount ?? 0,
    suffix: '次',
    hint: '含学生主动说明',
  },
  {
    label: '考试平均分',
    value: summary.value?.exam.avgScore ?? 0,
    suffix: '分',
    hint: `及格线 ${summary.value?.passLine ?? 60} 分`,
  },
  {
    label: '考试通过率',
    value: percent(summary.value?.exam.passRate),
    suffix: '%',
    hint: `已评分 ${summary.value?.exam.scoredCount ?? 0} 人`,
  },
]);

/** 章节完成率柱状图数据（百分比） */
const chapterBars = computed(() =>
  (summary.value?.progress.chapters ?? []).map((chapter) => ({
    hint: chapter.chapterName,
    label: chapter.chapterName,
    value: percent(chapter.completionRate),
  })),
);

/** 考试分数分布柱状图数据（人数） */
const scoreBars = computed(() =>
  (summary.value?.exam.distribution ?? []).map((item) => ({
    hint: `${item.label} 分区间`,
    label: item.label,
    value: item.count,
  })),
);

/** 提交趋势折线：近 7/30 天用 MM-DD，本学期/全部时间用 YYYY-MM */
const trendLabels = computed(() =>
  (summary.value?.trend ?? []).map((point) =>
    point.date.includes('-') && point.date.length === 10
      ? point.date.slice(5)
      : point.date,
  ),
);

const trendSeries = computed(() => [
  {
    name: '提交次数',
    color: 'hsl(var(--codify-primary))',
    data: (summary.value?.trend ?? []).map((point) => point.submissions),
  },
  {
    name: '迟交次数',
    color: '#f59e0b',
    data: (summary.value?.trend ?? []).map((point) => point.lateCount),
  },
]);

function percent(value?: number) {
  return Math.round((value ?? 0) * 1000) / 10;
}

async function loadSummary(requestId = ++summaryRequestId) {
  loadError.value = '';
  if (courseId.value == null) {
    summary.value = null;
    return;
  }
  loading.value = true;
  summary.value = null;
  try {
    const result = await teacherStatsApi.summary({
      classId: classId.value,
      courseId: courseId.value,
      range: range.value,
    });
    if (requestId === summaryRequestId) {
      summary.value = result;
    }
  } catch {
    if (requestId === summaryRequestId) {
      loadError.value = '统计数据加载失败，请重试。';
    }
  } finally {
    if (requestId === summaryRequestId) {
      loading.value = false;
    }
  }
}

async function loadClasses(course: number | null) {
  classes.value = course == null ? [] : await teacherStatsApi.classes(course);
  classId.value = null;
}

async function handleCourseChange(value: null | number) {
  const requestId = ++summaryRequestId;
  courseId.value = value;
  classes.value = [];
  classId.value = null;
  summary.value = null;
  loadError.value = '';
  if (value == null) {
    return;
  }
  loading.value = true;
  try {
    const result = await teacherStatsApi.classes(value);
    if (requestId === summaryRequestId) {
      classes.value = result;
    }
  } catch {
    if (requestId === summaryRequestId) {
      loadError.value = '班级列表加载失败，请重试。';
    }
    return;
  } finally {
    if (requestId === summaryRequestId) {
      loading.value = false;
    }
  }
  if (requestId === summaryRequestId) {
    await loadSummary(requestId);
  }
}

async function handleClassChange(value: null | number) {
  classId.value = value === 0 ? null : value;
  await loadSummary();
}

async function handleRangeChange(value: string | number) {
  range.value = String(value);
  await loadSummary();
}

async function loadCourses() {
  const visible = await courseApi.listVisibleCourses();
  courses.value = visible.filter((course) => course.teaching !== false);
  courseId.value = courses.value[0]?.id ?? null;
  await loadClasses(courseId.value);
  await loadSummary();
}

onMounted(loadCourses);
</script>

<template>
  <div class="h-full bg-[hsl(var(--codify-page))] p-6 text-[hsl(var(--codify-foreground))]">
    <div class="mx-auto max-w-[1400px]">
      <!-- 课程选择条：统计口径以课程为根，课程固定在页面最顶端 -->
      <section
        class="mb-4 rounded-2xl border border-[hsl(var(--codify-border))] bg-[hsl(var(--codify-surface))] px-5 py-3"
      >
        <div class="flex flex-wrap items-center gap-3">
          <span class="text-sm text-[hsl(var(--codify-muted))]">课程</span>
          <NSelect
            :value="courseId"
            :options="courseOptions"
            placeholder="选择课程"
            class="w-[260px]"
            @update:value="handleCourseChange"
          />
        </div>
      </section>

      <!-- 顶部：标题 + 筛选器（同一张卡片内对齐，避免右栏堆叠错位） -->
      <section
        class="mb-5 rounded-2xl border border-[hsl(var(--codify-border))] bg-[hsl(var(--codify-surface))] p-5"
      >
        <div class="flex flex-wrap items-start justify-between gap-5">
          <div class="min-w-[260px]">
            <h1 class="text-2xl font-semibold tracking-tight">教学统计</h1>
            <p class="mt-1 text-sm text-[hsl(var(--codify-muted))]">
              从班级活跃、学习进度、考试表现和作业提交四个维度了解教学情况。
            </p>
          </div>
          <div class="flex flex-wrap items-end gap-4">
            <div class="flex flex-col gap-1">
              <span class="text-xs text-[hsl(var(--codify-muted))]">班级</span>
              <NSelect
                :value="classId"
                :options="classOptions"
                placeholder="全部班级"
                class="w-[160px]"
                @update:value="handleClassChange"
              />
            </div>
            <div class="flex flex-col gap-1">
              <span class="text-xs text-[hsl(var(--codify-muted))]">统计范围</span>
              <NRadioGroup
                :value="range"
                size="small"
                @update:value="handleRangeChange"
              >
                <NRadioButton
                  v-for="item in rangeOptions"
                  :key="item.value"
                  :value="item.value"
                >
                  {{ item.label }}
                </NRadioButton>
              </NRadioGroup>
            </div>
          </div>
        </div>
        <div
          v-if="summary"
          class="mt-4 flex flex-wrap items-center gap-2 border-t border-[hsl(var(--codify-border))] pt-3 text-xs text-[hsl(var(--codify-muted))]"
        >
          <NTag size="small" :bordered="false" type="info">
            {{ summary.courseName || '当前课程' }}
          </NTag>
          <NTag size="small" :bordered="false">
            {{ summary.className || '全部班级' }}
          </NTag>
          <NTag size="small" :bordered="false">及格线 {{ summary.passLine }} 分</NTag>
          <NTag size="small" :bordered="false">{{ rangeLabel }}</NTag>
        </div>
      </section>

      <NSpin :show="loading">
        <NAlert v-if="loadError" type="error" class="mb-4" :bordered="false">
          <template #header>
            <div class="flex w-full items-center justify-between gap-4">
              <span>{{ loadError }}</span>
              <NButton size="tiny" @click="loadSummary()">重试</NButton>
            </div>
          </template>
        </NAlert>
        <NEmpty
          v-if="!summary && !loading && !loadError"
          description="暂无任课课程或统计数据"
          class="py-24"
        />

        <template v-else-if="summary">
          <!-- KPI：统一高度、标签在上数值在下 -->
          <div class="mb-5 grid grid-cols-2 gap-3 md:grid-cols-3 xl:grid-cols-6">
            <div
              v-for="item in metrics"
              :key="item.label"
              class="rounded-xl border border-[hsl(var(--codify-border))] bg-[hsl(var(--codify-surface))] px-4 py-3 transition-colors hover:border-[hsl(var(--codify-primary))]"
            >
              <div class="text-xs text-[hsl(var(--codify-muted))]">{{ item.label }}</div>
              <div class="mt-1 flex items-baseline gap-1">
                <span class="text-2xl font-semibold tracking-tight">{{ item.value }}</span>
                <span class="text-xs text-[hsl(var(--codify-muted))]">{{ item.suffix }}</span>
              </div>
              <div class="mt-1 truncate text-[11px] text-[hsl(var(--codify-muted))]">
                {{ item.hint }}
              </div>
            </div>
          </div>

          <!-- 两张柱状图并排 -->
          <div class="mb-5 grid grid-cols-1 gap-5 xl:grid-cols-2">
            <NCard
              size="small"
              class="border-[hsl(var(--codify-border))] bg-[hsl(var(--codify-surface))]"
            >
              <template #header>
                <div class="flex items-center justify-between gap-3">
                  <span class="font-medium">班级进度 · 章节完成率</span>
                  <NTag size="small" :bordered="false" type="success">
                    平均 {{ percent(summary.progress.chapterCompletionRate) }}%
                  </NTag>
                </div>
              </template>
              <BarChart
                :items="chapterBars"
                unit="%"
                empty-text="暂无章节数据"
                :height="230"
              />
            </NCard>

            <NCard
              size="small"
              class="border-[hsl(var(--codify-border))] bg-[hsl(var(--codify-surface))]"
            >
              <template #header>
                <div class="flex items-center justify-between gap-3">
                  <span class="font-medium">考试成绩分布</span>
                  <span class="text-xs text-[hsl(var(--codify-muted))]">
                    最高 {{ summary.exam.maxScore }} · 平均 {{ summary.exam.avgScore }} ·
                    最低 {{ summary.exam.minScore }}
                  </span>
                </div>
              </template>
              <BarChart
                :items="scoreBars"
                unit=" 人"
                empty-text="暂无考试成绩"
                :height="230"
              />
              <div
                class="mt-2 border-t border-[hsl(var(--codify-border))] pt-3 text-xs text-[hsl(var(--codify-muted))]"
              >
                参考率 {{ percent(summary.exam.attendanceRate) }}% · 已评分
                {{ summary.exam.scoredCount }} 人
              </div>
            </NCard>
          </div>

          <!-- 折线图：作业提交趋势 -->
          <NCard
            size="small"
            class="border-[hsl(var(--codify-border))] bg-[hsl(var(--codify-surface))]"
          >
            <template #header>
              <div class="flex flex-wrap items-center justify-between gap-3">
                <span class="font-medium">作业提交趋势</span>
                <div class="flex flex-wrap items-center gap-4 text-xs">
                  <span>
                    提交总次数
                    <b class="ml-1 text-base text-[hsl(var(--codify-primary))]">
                      {{ summary.practice.submissionCount }}
                    </b>
                  </span>
                  <span>
                    人均提交
                    <b class="ml-1 text-base">{{ summary.practice.avgSubmissions }}</b>
                  </span>
                  <span>
                    迟交次数
                    <b class="ml-1 text-base text-amber-500">{{ summary.practice.lateCount }}</b>
                  </span>
                </div>
              </div>
            </template>
            <LineChart
              :labels="trendLabels"
              :series="trendSeries"
              unit=" 次"
              :height="250"
            />
            <p class="mt-3 text-xs leading-6 text-[hsl(var(--codify-muted))]">
              统计口径：作业提交按课程与班级学生范围汇总；近 7/30 天按日、本学期与全部时间按月聚合。
              考试成绩使用教师改分后的最终成绩，练习记录不计入正式考试。
            </p>
          </NCard>
        </template>
      </NSpin>
    </div>
  </div>
</template>
