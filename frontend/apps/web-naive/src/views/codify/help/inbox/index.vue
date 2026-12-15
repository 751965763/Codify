<script setup lang="ts">
/**
 * 求助工单收件箱（Sprint 6，FR-07-01/03）：待处理求助单列表，
 * 按课程/状态筛选，显示错误类型标签；打开分享页定位问题。
 */
defineOptions({ name: 'HelpInbox' });

import { computed, onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';

import {
  NButton,
  NEmpty,
  NSelect,
  NSpin,
  NTag,
  useMessage,
} from 'naive-ui';

import { helpApi, type HelpApi } from '#/api/codify/help';
import { courseApi, type CourseApi } from '#/api/codify/course';

const router = useRouter();
const message = useMessage();
const loading = ref(false);
const items = ref<HelpApi.HelpRequestDTO[]>([]);
const courses = ref<CourseApi.CourseDTO[]>([]);
const filterCourse = ref<number | null>(null);
const filterStatus = ref<string | null>(null);

const STATUS_META: Record<string, { label: string; type: 'default' | 'info' | 'primary' | 'success' | 'warning' }> = {
  CLOSED: { label: '已关闭', type: 'default' },
  LOCATED: { label: '已定位', type: 'info' },
  PENDING: { label: '待处理', type: 'warning' },
  RESOLVED: { label: '已解决', type: 'success' },
};

const courseOptions = computed(() => [
  { label: '全部课程', value: 0 },
  ...courses.value.map((c) => ({ label: c.name, value: c.id })),
]);

const statusOptions = [
  { label: '全部状态', value: 'ALL' },
  { label: '待处理', value: 'PENDING' },
  { label: '已定位', value: 'LOCATED' },
  { label: '已解决', value: 'RESOLVED' },
  { label: '已关闭', value: 'CLOSED' },
];

const filtered = computed(() =>
  items.value.filter((item) => {
    const courseOk = !filterCourse.value || item.courseId === filterCourse.value;
    const statusOk = !filterStatus.value || filterStatus.value === 'ALL' || item.status === filterStatus.value;
    return courseOk && statusOk;
  }),
);

/** 高频错误类型 TOP（FR-07-04，P2 简化为列表） */
const topErrorTags = computed(() => {
  const counter = new Map<string, number>();
  for (const item of items.value) {
    for (const tag of (item.errorTags ?? '').split(',').filter(Boolean)) {
      counter.set(tag, (counter.get(tag) ?? 0) + 1);
    }
  }
  return [...counter.entries()]
    .sort((a, b) => b[1] - a[1])
    .slice(0, 10)
    .map(([tag, count]) => ({ tag, count }));
});

async function load() {
  loading.value = true;
  try {
    const [list, courseList] = await Promise.all([
      helpApi.list(),
      courseApi.listVisibleCourses(),
    ]);
    items.value = list ?? [];
    courses.value = courseList ?? [];
  } finally {
    loading.value = false;
  }
}

/**
 * 打开分享页定位：与「我的课程 → 进入实验」一致，同步开新标签页。
 *
 * <p>列表已带回有效分享短码，直接在点击手势内 window.open，避免
 * await 之后弹出窗口被浏览器拦截（此前同页跳转会复用当前标签）。
 */
function openShare(item: HelpApi.HelpRequestDTO) {
  if (item.shareCode) {
    openShareTab(item.shareCode);
    return;
  }
  // 极少数历史工单没有有效短链：先签发再开；仍被拦截则回退当前页跳转
  void helpApi.shareUrl(item.id).then((link) => {
    if (!openShareTab(link.shortCode)) {
      router.push(`/s/${link.shortCode}`);
    }
  });
}

/** 在点击手势内同步打开分享页标签页，返回 null 表示被浏览器拦截。 */
function openShareTab(shortCode: string) {
  const href = router.resolve({ name: 'ShareView', params: { code: shortCode } }).href;
  const url = new URL(href, window.location.href).href;
  const tab = window.open(url, '_blank');
  if (!tab) {
    message.warning('浏览器拦截了新标签页，请允许本站弹出窗口');
    return null;
  }
  return tab;
}

/** 拆分工单错误标签，供卡片标签展示。 */
function errorTags(item: HelpApi.HelpRequestDTO) {
  return (item.errorTags ?? '').split(',').filter(Boolean);
}

onMounted(load);
</script>

<template>
  <div class="p-4">
    <!-- 课程选择条：工单按课程过滤，课程固定在页面最顶端 -->
    <div
      class="mb-3 flex flex-wrap items-center gap-2 rounded-lg border border-gray-200 bg-gray-50/60 px-3 py-2 dark:border-gray-700 dark:bg-gray-800/40"
    >
      <span class="whitespace-nowrap text-sm text-gray-500">课程</span>
      <NSelect
        v-model:value="filterCourse"
        size="small"
        class="!w-56"
        :options="courseOptions"
        placeholder="课程"
      />
      <NSelect
        v-model:value="filterStatus"
        size="small"
        class="!w-32"
        :options="statusOptions"
        placeholder="状态"
      />
      <NButton size="small" @click="load">刷新</NButton>
    </div>

    <div class="mb-3 text-base font-semibold">求助工单</div>

    <!-- 高频错误类型 TOP 10（FR-07-04） -->
    <div v-if="topErrorTags.length > 0" class="mb-4 rounded-lg border border-gray-200 bg-white p-3 dark:border-gray-700 dark:bg-gray-800">
      <div class="mb-2 text-xs font-medium text-gray-500">高频错误类型 TOP 10（按求助单标签计数）</div>
      <div class="flex flex-wrap gap-2">
        <NTag v-for="t in topErrorTags" :key="t.tag" size="small" :bordered="false" type="error">
          {{ t.tag }} × {{ t.count }}
        </NTag>
      </div>
    </div>

    <NSpin :show="loading">
      <NEmpty v-if="filtered.length === 0 && !loading" description="暂无求助单" class="mt-16" />
      <div v-else class="grid grid-cols-1 gap-4 md:grid-cols-2 xl:grid-cols-3">
        <div
          v-for="item in filtered"
          :key="item.id"
          class="flex flex-col overflow-hidden rounded-xl border border-gray-200 bg-white shadow-sm transition duration-150 hover:-translate-y-0.5 hover:shadow-md dark:border-gray-700 dark:bg-gray-800"
        >
          <!-- 卡片头：课程名称 + 处理状态 -->
          <div class="flex items-center gap-2 border-b border-gray-100 px-4 py-3 dark:border-gray-700">
            <NTag size="small" type="info">{{ item.courseName || '未关联课程' }}</NTag>
            <NTag
              size="small"
              :bordered="false"
              :type="STATUS_META[item.status]?.type ?? 'default'"
              class="ml-auto"
            >
              {{ STATUS_META[item.status]?.label ?? item.status }}
            </NTag>
          </div>

          <div class="flex flex-1 flex-col gap-2 p-4">
            <!-- 问题标题 -->
            <div class="line-clamp-2 text-base font-semibold leading-snug" :title="item.title">
              {{ item.title }}
            </div>
            <!-- 同学名称 + 工单编号 + 时间 -->
            <div class="flex flex-wrap items-center gap-1.5 text-xs text-gray-500 dark:text-gray-400">
              <span class="font-medium text-gray-700 dark:text-gray-200">
                {{ item.studentName || '未知同学' }}
              </span>
              <span class="text-gray-300">·</span>
              <span>工单 #{{ item.id }}</span>
              <span class="text-gray-300">·</span>
              <span>{{ item.createdAt?.replace('T', ' ').slice(0, 16) }}</span>
            </div>
            <!-- 问题描述 -->
            <div class="line-clamp-3 min-h-12 text-xs leading-relaxed text-gray-500 dark:text-gray-400">
              {{ item.description || '同学未填写问题描述' }}
            </div>
            <div v-if="errorTags(item).length > 0" class="mt-auto flex flex-wrap gap-1.5 pt-1">
              <NTag
                v-for="tag in errorTags(item)"
                :key="tag"
                size="tiny"
                type="error"
                :bordered="false"
              >
                {{ tag }}
              </NTag>
            </div>
          </div>

          <div class="flex items-center justify-between border-t border-gray-100 px-4 py-2.5 dark:border-gray-700">
            <span class="text-xs text-gray-400">
              {{ item.status === 'PENDING' ? '等待教师处理' : '查看求助现场' }}
            </span>
            <NButton size="small" type="primary" ghost @click="openShare(item)">
              打开分享页定位
            </NButton>
          </div>
        </div>
      </div>
    </NSpin>
  </div>
</template>
