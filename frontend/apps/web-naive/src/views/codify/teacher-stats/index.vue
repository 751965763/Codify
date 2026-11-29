<script setup lang="ts">
defineOptions({ name: 'TeacherStats' });

import { computed, onMounted, ref } from 'vue';

import {
  NAlert,
  NCard,
  NEmpty,
  NGrid,
  NGridItem,
  NProgress,
  NRadioButton,
  NRadioGroup,
  NSelect,
  NSpin,
  NStatistic,
} from 'naive-ui';

import { courseApi, type CourseApi } from '#/api/codify/course';
import {
  teacherStatsApi,
  type TeacherStatsApi,
} from '#/api/codify/teacher-stats';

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

const metrics = computed(() => [
  {
    label: '选课学生',
    value: summary.value?.overview.studentCount ?? 0,
    suffix: '人',
  },
  {
    label: '活跃学生',
    value: summary.value?.overview.activeCount ?? 0,
    suffix: '人',
  },
  {
    label: '人均作业提交',
    value: summary.value?.practice.avgSubmissions ?? 0,
    suffix: '次',
  },
  {
    label: '迟交提交',
    value: summary.value?.practice.lateCount ?? 0,
    suffix: '次',
  },
  {
    label: '考试平均分',
    value: summary.value?.exam.avgScore ?? 0,
    suffix: '分',
  },
  {
    label: '考试通过率',
    value: percent(summary.value?.exam.passRate),
    suffix: '%',
  },
]);

const maxDistribution = computed(() =>
  Math.max(1, ...(summary.value?.exam.distribution ?? []).map((item) => item.count)),
);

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
      <header class="mb-6 flex flex-wrap items-end justify-between gap-4">
        <div>
          <h1 class="text-2xl font-semibold tracking-tight">教学统计</h1>
          <p class="mt-1 text-sm text-[hsl(var(--codify-muted))]">
            从班级活跃、学习进度、考试表现和作业提交四个维度了解教学情况。
          </p>
        </div>
        <div class="flex flex-wrap gap-3">
          <NSelect
            :value="courseId"
            :options="courseOptions"
            placeholder="选择课程"
            class="w-[220px]"
            @update:value="handleCourseChange"
          />
          <NSelect
            :value="classId"
            :options="classOptions"
            placeholder="选择班级"
            class="w-[160px]"
            @update:value="handleClassChange"
          />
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
      </header>

      <NSpin :show="loading">
        <NAlert v-if="loadError" type="error" class="mb-4" :bordered="false">
          <template #header>
            <div class="flex w-full items-center justify-between gap-4">
              <span>{{ loadError }}</span>
              <NButton size="tiny" @click="loadSummary()">重试</NButton>
            </div>
          </template>
        </NAlert>
        <NEmpty v-if="!summary && !loading && !loadError" description="暂无任课课程或统计数据" class="py-24" />

        <template v-else-if="summary">
          <div class="mb-4 flex flex-wrap items-center gap-2 text-sm text-[hsl(var(--codify-muted))]">
            <span class="font-medium text-[hsl(var(--codify-foreground))]">
              {{ summary.courseName || '当前课程' }}
            </span>
            <span>/</span>
            <span>{{ summary.className || '全部班级' }}</span>
            <span>·</span>
            <span>及格线 {{ summary.passLine }} 分</span>
          </div>

          <NGrid :cols="6" :x-gap="16" :y-gap="16" class="mb-5" responsive="screen">
            <NGridItem v-for="item in metrics" :key="item.label">
              <NCard size="small" class="border-[hsl(var(--codify-border))] bg-[hsl(var(--codify-surface))]">
                <NStatistic :label="item.label">
                  <span class="text-2xl">{{ item.value }}</span>
                  <span class="ml-1 text-xs text-[hsl(var(--codify-muted))]">{{ item.suffix }}</span>
                </NStatistic>
              </NCard>
            </NGridItem>
          </NGrid>

          <div class="grid grid-cols-1 gap-5 xl:grid-cols-3">
            <NCard size="small" title="班级进度" class="border-[hsl(var(--codify-border))] bg-[hsl(var(--codify-surface))]">
              <div class="mb-5">
                <div class="mb-2 flex items-center justify-between text-sm">
                  <span>平均章节完成率</span>
                  <span class="font-semibold text-[hsl(var(--codify-primary))]">
                    {{ percent(summary.progress.chapterCompletionRate) }}%
                  </span>
                </div>
                <NProgress
                  type="line"
                  :percentage="percent(summary.progress.chapterCompletionRate)"
                  :show-indicator="false"
                  :height="8"
                />
              </div>
              <div class="grid max-h-[360px] gap-3 overflow-auto pr-1">
                <div v-for="chapter in summary.progress.chapters" :key="chapter.chapterId">
                  <div class="mb-1 flex items-center justify-between gap-3 text-xs">
                    <span class="truncate">{{ chapter.chapterName }}</span>
                    <span class="shrink-0 text-[hsl(var(--codify-muted))]">
                      {{ percent(chapter.completionRate) }}%
                    </span>
                  </div>
                  <NProgress
                    type="line"
                    status="success"
                    :percentage="percent(chapter.completionRate)"
                    :show-indicator="false"
                    :height="5"
                  />
                </div>
                <NEmpty v-if="summary.progress.chapters.length === 0" description="暂无章节数据" />
              </div>
            </NCard>

            <NCard size="small" title="考试成绩分布" class="border-[hsl(var(--codify-border))] bg-[hsl(var(--codify-surface))]">
              <div class="mb-4 grid grid-cols-3 gap-2 text-center">
                <div>
                  <div class="text-xs text-[hsl(var(--codify-muted))]">最高分</div>
                  <div class="text-lg font-semibold">{{ summary.exam.maxScore }}</div>
                </div>
                <div>
                  <div class="text-xs text-[hsl(var(--codify-muted))]">平均分</div>
                  <div class="text-lg font-semibold">{{ summary.exam.avgScore }}</div>
                </div>
                <div>
                  <div class="text-xs text-[hsl(var(--codify-muted))]">最低分</div>
                  <div class="text-lg font-semibold">{{ summary.exam.minScore }}</div>
                </div>
              </div>
              <div v-if="summary.exam.distribution.length === 0" class="py-12">
                <NEmpty description="暂无考试成绩" />
              </div>
              <div v-else class="grid gap-4">
                <div v-for="item in summary.exam.distribution" :key="item.label">
                  <div class="mb-1 flex items-center justify-between text-xs">
                    <span>{{ item.label }} 分</span>
                    <span class="text-[hsl(var(--codify-muted))]">{{ item.count }} 人</span>
                  </div>
                  <div class="h-2 overflow-hidden rounded-full bg-[hsl(var(--codify-surface-muted))]">
                    <div
                      class="h-full rounded-full bg-[hsl(var(--codify-primary))]"
                      :style="{ width: `${(item.count / maxDistribution) * 100}%` }"
                    />
                  </div>
                </div>
              </div>
              <div class="mt-5 border-t border-[hsl(var(--codify-border))] pt-4 text-xs text-[hsl(var(--codify-muted))]">
                参考率 {{ percent(summary.exam.attendanceRate) }}% · 已评分 {{ summary.exam.scoredCount }} 人
              </div>
            </NCard>

            <NCard size="small" title="作业提交" class="border-[hsl(var(--codify-border))] bg-[hsl(var(--codify-surface))]">
              <div class="grid gap-4">
                <div class="rounded-xl bg-[hsl(var(--codify-primary-soft))] p-4">
                  <div class="text-xs text-[hsl(var(--codify-muted))]">提交总次数</div>
                  <div class="mt-1 text-3xl font-semibold text-[hsl(var(--codify-primary))]">
                    {{ summary.practice.submissionCount }}
                  </div>
                </div>
                <div class="grid grid-cols-2 gap-3">
                  <div class="rounded-xl border border-[hsl(var(--codify-border))] p-4">
                    <div class="text-xs text-[hsl(var(--codify-muted))]">人均提交</div>
                    <div class="mt-1 text-xl font-semibold">{{ summary.practice.avgSubmissions }}</div>
                  </div>
                  <div class="rounded-xl border border-[hsl(var(--codify-border))] p-4">
                    <div class="text-xs text-[hsl(var(--codify-muted))]">迟交次数</div>
                    <div class="mt-1 text-xl font-semibold">{{ summary.practice.lateCount }}</div>
                  </div>
                </div>
                <p class="text-xs leading-6 text-[hsl(var(--codify-muted))]">
                  统计口径：作业提交按课程与班级学生范围汇总；考试成绩使用教师改分后的最终成绩，练习记录不计入正式考试。
                </p>
              </div>
            </NCard>
          </div>
        </template>
      </NSpin>
    </div>
  </div>
</template>
