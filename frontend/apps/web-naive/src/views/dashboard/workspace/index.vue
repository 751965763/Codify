<script lang="ts" setup>
/**
 * 工作台（Codify 教学平台，按角色区分的快捷入口）：
 * 学生 = 继续上次实验（课程卡片 + 进入实验）+ 快捷操作（提交作业/一键求助入口说明）；
 * 教师 = 求助工单 / 课程管理 / 平台监控 快捷入口 + 最近求助。
 * 数据源：GET /api/v1/dashboard（角色感知聚合，与分析页共用）。
 */
defineOptions({ name: 'DashboardWorkspace' });

import { computed, onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';

import {
  NButton,
  NCard,
  NEmpty,
  NGrid,
  NGridItem,
  NSpin,
  NTag,
  useMessage,
} from 'naive-ui';

import { helpApi, type HelpApi } from '#/api/codify/help';
import { workspaceApi } from '#/api/codify/workspace';
import { useAccessStore } from '@vben/stores';

interface DashboardVO {
  admin: null | { helpPending: number };
  nickname: string;
  role: string;
  student: null | {
    courses: {
      assignmentCount: number;
      id: number;
      mySubmissions: number;
      name: string;
      snapshotCount: number;
    }[];
    pendingHelp: number;
  };
  teacher: null | {
    helpByStatus: Record<string, number>;
    recentHelpRequests: {
      createdAt: string;
      id: number;
      status: string;
      title: string;
    }[];
  };
}

const router = useRouter();
const message = useMessage();

const loading = ref(true);
const data = ref<DashboardVO | null>(null);

const role = computed(() => data.value?.role ?? 'student');
const nickname = computed(() => data.value?.nickname ?? '');
const studentCourses = computed(() => data.value?.student?.courses ?? []);
const teacherHelp = computed(() => data.value?.teacher?.recentHelpRequests ?? []);
const pendingTeacherHelp = computed(() => data.value?.teacher?.helpByStatus?.PENDING ?? 0);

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
    const resp = await fetch('/api/v1/dashboard', {
      headers: {
        Authorization: `Bearer ${useAccessStore().accessToken ?? ''}`,
      },
    });
    const body = (await resp.json()) as { code: number; data: DashboardVO };
    if (body.code !== 0) {
      throw new Error(body.message ?? '加载失败');
    }
    data.value = body.data;
  } finally {
    loading.value = false;
  }
}

onMounted(load);
</script>

<template>
  <div class="p-4">
    <NSpin :show="loading">
      <div class="mb-4 text-lg font-semibold">
        {{ nickname }} 的工作台
      </div>

      <!-- ==================== 学生视角 ==================== -->
      <template v-if="role === 'student'">
        <div class="mb-2 text-sm font-medium">继续实验</div>
        <NEmpty v-if="studentCourses.length === 0" description="暂无课程，请联系教师加课" />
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
                快照 {{ course.snapshotCount }} 份
              </div>
            </NCard>
          </NGridItem>
        </NGrid>

        <div class="mb-2 text-sm font-medium">快捷操作</div>
        <div class="flex flex-wrap gap-3">
          <NCard size="small" class="w-64 cursor-pointer hover:shadow-md" @click="router.push('/courses')">
            <div class="font-medium">我的课程</div>
            <div class="text-xs text-gray-400">查看课程与作业列表</div>
          </NCard>
          <NCard size="small" class="w-64 cursor-pointer hover:shadow-md" @click="router.push('/help-requests')">
            <div class="font-medium">我的求助</div>
            <div class="text-xs text-gray-400">查看求助状态与教师批注</div>
          </NCard>
        </div>
      </template>

      <!-- ==================== 教师视角 ==================== -->
      <template v-else-if="role === 'teacher'">
        <div class="mb-2 text-sm font-medium">教学管理快捷入口</div>
        <NGrid :cols="3" :x-gap="16" :y-gap="16" class="mb-4">
          <NGridItem>
            <NCard size="small" class="cursor-pointer hover:shadow-md" @click="router.push('/help-requests')">
              <div class="font-medium">求助工单</div>
              <div class="mt-1 flex items-center gap-2">
                <NTag size="small" :bordered="false" type="warning">
                  待处理 {{ pendingTeacherHelp }}
                </NTag>
                <span class="text-xs text-gray-400">学生求助定位与批注</span>
              </div>
            </NCard>
          </NGridItem>
          <NGridItem>
            <NCard size="small" class="cursor-pointer hover:shadow-md" @click="router.push('/courses/manage')">
              <div class="font-medium">课程管理</div>
              <div class="text-xs text-gray-400">课程 / 班级 / 选课名单 / 作业发布与批改</div>
            </NCard>
          </NGridItem>
          <NGridItem>
            <NCard size="small" class="cursor-pointer hover:shadow-md" @click="router.push('/courses')">
              <div class="font-medium">我的课程</div>
              <div class="text-xs text-gray-400">任教课程总览</div>
            </NCard>
          </NGridItem>
        </NGrid>

        <div class="mb-2 text-sm font-medium">最近学生求助</div>
        <NEmpty v-if="teacherHelp.length === 0" description="暂无学生求助" />
        <div
          v-for="hr in teacherHelp"
          :key="hr.id"
          class="mb-2 flex cursor-pointer items-center justify-between rounded border border-gray-200 bg-white p-2 text-xs dark:border-gray-700 dark:bg-gray-800 hover:shadow-sm"
          @click="openShare(hr)"
        >
          <span class="font-medium">#{{ hr.id }} {{ hr.title }}</span>
          <NTag size="tiny" :bordered="false" :type="hr.status === 'PENDING' ? 'warning' : 'default'">
            {{ hr.status }}
          </NTag>
        </div>
      </template>

      <!-- ==================== 管理员视角 ==================== -->
      <template v-else>
        <div class="mb-2 text-sm font-medium">管理快捷入口</div>
        <div class="flex flex-wrap gap-3">
          <NCard size="small" class="w-64 cursor-pointer hover:shadow-md" @click="router.push('/admin/metrics')">
            <div class="font-medium">平台监控</div>
            <div class="text-xs text-gray-400">在线编辑 / 预览错误率 / 快照失败率</div>
          </NCard>
          <NCard size="small" class="w-64 cursor-pointer hover:shadow-md" @click="router.push('/courses/manage')">
            <div class="font-medium">课程管理</div>
            <div class="text-xs text-gray-400">全部课程维护</div>
          </NCard>
        </div>
      </template>
    </NSpin>
  </div>
</template>
