<script lang="ts" setup>
/**
 * 分析页（Codify 教学平台，按角色区分）：
 * 学生 = 我的课程卡片（进入实验）+ 最近提交 + 我的求助；
 * 教师 = 任教课程 + 待处理求助（打开分享页）+ 最近提交 + 错误标签；
 * 管理员 = 平台实体计数（明细见「平台运维 → 平台监控」）。
 * 数据源：GET /api/v1/dashboard（角色感知聚合）。
 */
defineOptions({ name: 'DashboardAnalytics' });

import { computed, onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';
import { useAccessStore } from '@vben/stores';

import {
  NButton,
  NCard,
  NEmpty,
  NGrid,
  NGridItem,
  NStatistic,
  NSpin,
  NTag,
  useMessage,
} from 'naive-ui';

import { helpApi, type HelpApi } from '#/api/codify/help';
import { workspaceApi } from '#/api/codify/workspace';

interface DashboardVO {
  admin: null | {
    courseCount: number;
    helpPending: number;
    snapshotCount: number;
    userCount: number;
    workspaceCount: number;
  };
  nickname: string;
  role: string;
  student: null | {
    courses: {
      assignmentCount: number;
      helpCount: number;
      id: number;
      mySubmissions: number;
      name: string;
      snapshotCount: number;
    }[];
    myHelpRequests: HelpApi.HelpRequestDTO[];
    mySubmissionTotal: number;
    pendingHelp: number;
    recentSubmissions: {
      assignmentTitle: string;
      attemptNo: number;
      gitCommit: string;
      score: null | number;
      status: string;
      submittedAt: string;
    }[];
  };
  teacher: null | {
    courses: {
      assignmentCount: number;
      classCount: number;
      helpPending: number;
      id: number;
      name: string;
      studentCount: number;
    }[];
    helpByStatus: Record<string, number>;
    recentHelpRequests: {
      createdAt: string;
      errorTags: null | string;
      id: number;
      status: string;
      title: string;
    }[];
    recentSubmissions: {
      assignmentTitle: string;
      attemptNo: number;
      gitCommit: string;
      score: null | number;
      status: string;
      submittedAt: string;
      studentName: null | string;
    }[];
    studentTotal: number;
  };
}

const router = useRouter();
const message = useMessage();

const loading = ref(true);
const data = ref<DashboardVO | null>(null);

const role = computed(() => data.value?.role ?? 'student');
const nickname = computed(() => data.value?.nickname ?? '');

const studentCourses = computed(() => data.value?.student?.courses ?? []);
const studentRecentSubs = computed(() => data.value?.student?.recentSubmissions ?? []);
const myHelp = computed(() => data.value?.student?.myHelpRequests ?? []);
const mySubmissionTotal = computed(() => data.value?.student?.mySubmissionTotal ?? 0);
const pendingHelp = computed(() => data.value?.student?.pendingHelp ?? 0);
const snapshotTotal = computed(() =>
  studentCourses.value.reduce((sum, c) => sum + c.snapshotCount, 0),
);

const teacherCourses = computed(() => data.value?.teacher?.courses ?? []);
const teacherHelp = computed(() => data.value?.teacher?.recentHelpRequests ?? []);
const teacherHelpByStatus = computed(() => data.value?.teacher?.helpByStatus ?? {});
const teacherRecentSubs = computed(() => data.value?.teacher?.recentSubmissions ?? []);
const teacherStudentTotal = computed(() => data.value?.teacher?.studentTotal ?? 0);
const pendingTeacherHelp = computed(() => teacherHelpByStatus.value.PENDING ?? 0);

const adminStats = computed(() => data.value?.admin);

const STATUS_META: Record<
  string,
  { label: string; type: 'default' | 'info' | 'primary' | 'success' | 'warning' }
> = {
  CLOSED: { label: '已关闭', type: 'default' },
  LOCATED: { label: '已定位', type: 'info' },
  PENDING: { label: '待处理', type: 'warning' },
  RESOLVED: { label: '已解决', type: 'success' },
};

async function enterWorkspace(courseId: number) {
  try {
    const workspace = await workspaceApi.createWorkspace(courseId);
    message.success('已进入 Coding工作台');
    await router.push(`/workspace/${workspace.id}`);
  } catch {
    // 拦截器统一提示
  }
}

async function openShare(hr: HelpApi.HelpRequestDTO) {
  try {
    const link = await helpApi.shareUrl(hr.id);
    await router.push(`/s/${link.shortCode}`);
  } catch {
    // 拦截器统一提示
  }
}

async function load() {
  loading.value = true;
  try {
    data.value = await requestDashboard();
  } finally {
    loading.value = false;
  }
}

async function requestDashboard(): Promise<DashboardVO> {
  const resp = await fetch('/api/v1/dashboard', {
    headers: {
      Authorization: `Bearer ${useAccessStore().accessToken ?? ''}`,
    },
  });
  const body = (await resp.json()) as { code: number; data: DashboardVO };
  if (body.code !== 0) {
    throw new Error(body.message ?? '加载失败');
  }
  return body.data;
}


onMounted(load);
</script>

<template>
  <div class="p-4">
    <NSpin :show="loading">
      <div class="mb-4 text-lg font-semibold">
        {{ nickname }}，欢迎回来 👋
      </div>

      <!-- ==================== 学生视角 ==================== -->
      <template v-if="role === 'student'">
        <NGrid :cols="4" :x-gap="16" class="mb-4">
          <NGridItem>
            <NCard size="small"><NStatistic label="我的课程" :value="studentCourses.length" /></NCard>
          </NGridItem>
          <NGridItem>
            <NCard size="small"><NStatistic label="我的提交次数" :value="mySubmissionTotal" /></NCard>
          </NGridItem>
          <NGridItem>
            <NCard size="small"><NStatistic label="累计快照" :value="snapshotTotal" /></NCard>
          </NGridItem>
          <NGridItem>
            <NCard size="small"><NStatistic label="待处理求助" :value="pendingHelp" /></NCard>
          </NGridItem>
        </NGrid>

        <div class="mb-2 text-sm font-medium">我的课程</div>
        <NEmpty v-if="studentCourses.length === 0" description="暂无课程，请联系教师加课" class="mb-4" />
        <NGrid v-else :cols="3" :x-gap="16" :y-gap="16" class="mb-4">
          <NGridItem v-for="course in studentCourses" :key="course.id">
            <NCard size="small" :title="course.name">
              <template #header-extra>
                <NButton size="tiny" type="primary" @click="enterWorkspace(course.id)">
                  进入实验
                </NButton>
              </template>
              <div class="text-xs text-gray-500">
                作业 {{ course.assignmentCount }} 个 · 我的提交 {{ course.mySubmissions }} 次 ·
                快照 {{ course.snapshotCount }} 份 · 求助 {{ course.helpCount }} 次
              </div>
            </NCard>
          </NGridItem>
        </NGrid>

        <div class="grid grid-cols-1 gap-4 lg:grid-cols-2">
          <NCard size="small" title="最近提交">
            <NEmpty v-if="studentRecentSubs.length === 0" description="还没有提交记录" />
            <div v-for="sub in studentRecentSubs" :key="sub.assignmentTitle + sub.attemptNo" class="mb-2 flex items-center justify-between text-xs">
              <span class="font-medium">{{ sub.assignmentTitle }}</span>
              <span class="flex items-center gap-2 text-gray-400">
                第 {{ sub.attemptNo }} 次 · {{ sub.gitCommit?.slice(0, 8) }}
              </span>
              <NTag size="tiny" :bordered="false" :type="sub.score !== null ? 'success' : 'default'">
                {{ sub.score !== null ? `${sub.score} 分` : '未评分' }}
              </NTag>
            </div>
          </NCard>

          <NCard size="small" title="我的求助">
            <NEmpty v-if="myHelp.length === 0" description="还没有发起过求助（工作台 Ctrl+K → 一键求助）" />
            <div v-for="hr in myHelp" :key="hr.id" class="mb-2 flex items-center justify-between text-xs">
              <span class="font-medium">{{ hr.title }}</span>
              <NTag size="tiny" :type="STATUS_META[hr.status]?.type ?? 'default'" :bordered="false">
                {{ STATUS_META[hr.status]?.label ?? hr.status }}
              </NTag>
            </div>
          </NCard>
        </div>
      </template>

      <!-- ==================== 教师视角 ==================== -->
      <template v-else-if="role === 'teacher'">
        <NGrid :cols="4" :x-gap="16" class="mb-4">
          <NGridItem>
            <NCard size="small"><NStatistic label="任教课程" :value="teacherCourses.length" /></NCard>
          </NGridItem>
          <NGridItem>
            <NCard size="small"><NStatistic label="学生总数" :value="teacherStudentTotal" /></NCard>
          </NGridItem>
          <NGridItem>
            <NCard size="small"><NStatistic label="待处理求助" :value="pendingTeacherHelp" /></NCard>
          </NGridItem>
          <NGridItem>
            <NCard size="small"><NStatistic label="最近提交条数" :value="teacherRecentSubs.length" /></NCard>
          </NGridItem>
        </NGrid>

        <div class="grid grid-cols-1 gap-4 lg:grid-cols-2">
          <NCard size="small" title="最近求助（点击进入分享页定位）">
            <NEmpty v-if="teacherHelp.length === 0" description="暂无学生求助" />
            <div
              v-for="hr in teacherHelp"
              :key="hr.id"
              class="mb-2 flex cursor-pointer items-center justify-between rounded p-1 text-xs hover:bg-gray-100 dark:hover:bg-gray-700"
              @click="openShare(hr)"
            >
              <span class="font-medium">#{{ hr.id }} {{ hr.title }}</span>
              <span class="flex items-center gap-1 text-gray-400">
                {{ hr.studentName }}
                <NTag size="tiny" :type="STATUS_META[hr.status]?.type ?? 'default'" :bordered="false">
                  {{ STATUS_META[hr.status]?.label ?? hr.status }}
                </NTag>
              </span>
            </div>
            <NButton size="tiny" class="mt-2" @click="router.push('/help-requests')">
              进入求助工单 →
            </NButton>
          </NCard>

          <NCard size="small" title="全班最近提交">
            <NEmpty v-if="teacherRecentSubs.length === 0" description="暂无学生提交" />
            <div v-for="sub in teacherRecentSubs" :key="sub.submissionId" class="mb-2 flex items-center justify-between text-xs">
              <span>
                <span class="font-medium">{{ sub.studentName }}</span>
                · {{ sub.assignmentTitle }} · 第 {{ sub.attemptNo }} 次
              </span>
              <NTag size="tiny" :bordered="false" :type="sub.score !== null ? 'success' : 'default'">
                {{ sub.score !== null ? `${sub.score} 分` : '未评分' }}
              </NTag>
            </div>
          </NCard>
        </div>

        <div class="mt-4 mb-2 text-sm font-medium">任教课程</div>
        <NGrid :cols="3" :x-gap="16" :y-gap="16">
          <NGridItem v-for="course in teacherCourses" :key="course.id">
            <NCard size="small" :title="course.name">
              <template #header-extra>
                <NButton size="tiny" @click="router.push('/courses/manage')">管理</NButton>
              </template>
              <div class="text-xs text-gray-500">
                学生 {{ course.studentCount }} · 班级 {{ course.classCount }} ·
                作业 {{ course.assignmentCount }} · 待处理求助 {{ course.helpPending }}
              </div>
            </NCard>
          </NGridItem>
        </NGrid>
      </template>

      <!-- ==================== 管理员视角 ==================== -->
      <template v-else>
        <NGrid :cols="4" :x-gap="16" :y-gap="16">
          <NGridItem>
            <NCard size="small"><NStatistic label="平台用户" :value="adminStats?.userCount ?? 0" /></NCard>
          </NGridItem>
          <NGridItem>
            <NCard size="small"><NStatistic label="课程数" :value="adminStats?.courseCount ?? 0" /></NCard>
          </NGridItem>
          <NGridItem>
            <NCard size="small"><NStatistic label="代码快照" :value="adminStats?.snapshotCount ?? 0" /></NCard>
          </NGridItem>
          <NGridItem>
            <NCard size="small"><NStatistic label="工作区" :value="adminStats?.workspaceCount ?? 0" /></NCard>
          </NGridItem>
          <NGridItem>
            <NCard size="small"><NStatistic label="待处理求助" :value="adminStats?.helpPending ?? 0" /></NCard>
          </NGridItem>
        </NGrid>
        <div class="mt-4">
          <NButton size="small" type="primary" @click="router.push('/admin/metrics')">
            前往平台监控 →
          </NButton>
        </div>
      </template>
    </NSpin>
  </div>
</template>
