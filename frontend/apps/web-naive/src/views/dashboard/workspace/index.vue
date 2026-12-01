<script setup lang="ts">
defineOptions({ name: 'DashboardWorkspace' });

/**
 * 工作台：重点菜单导航页。
 * 按角色裁剪入口（学生=学习中心+课程活动，教师=学习中心+教学管理+课程活动，管理员=全部），
 * 纯静态渲染，不依赖后端聚合接口。
 */
import type { Component } from 'vue';

import { computed } from 'vue';
import { useRouter } from 'vue-router';

import { NCard, NGrid, NGridItem, NIcon } from 'naive-ui';
import { createIconifyIcon } from '@vben/icons';
import { useUserStore } from '@vben/stores';

interface NavItem {
  title: string;
  desc: string;
  path: string;
  icon: Component;
}

interface NavGroup {
  title: string;
  desc: string;
  icon: Component;
  items: NavItem[];
}

const router = useRouter();
const userStore = useUserStore();

const roles = computed(() => userStore.userInfo?.roles ?? []);
const isAdmin = computed(() => roles.value.includes('super-admin'));
const canTeach = computed(() => isAdmin.value || roles.value.includes('teacher'));
const canLearn = computed(
  () => isAdmin.value || roles.value.includes('teacher') || roles.value.includes('student'),
);

const pageIcon = createIconifyIcon('lucide:layout-dashboard');

const studyItems: NavItem[] = [
  {
    title: '我的课程',
    desc: '查看课程与作业列表',
    path: '/courses',
    icon: createIconifyIcon('lucide:book-open'),
  },
  {
    title: '我的求助',
    desc: '提交求助并查看教师批注',
    path: '/help-requests',
    icon: createIconifyIcon('lucide:message-circle'),
  },
];

const activityItems: NavItem[] = [
  {
    title: '作业管理',
    desc: '发布与批改作业',
    path: '/assignments/manage',
    icon: createIconifyIcon('lucide:clipboard-list'),
  },
  {
    title: '上机题目管理',
    desc: '维护上机练习与考试题目',
    path: '/exam/questions',
    icon: createIconifyIcon('lucide:file'),
  },
  {
    title: '上机练习',
    desc: '进入实验环境完成练习',
    path: '/exam/list',
    icon: createIconifyIcon('lucide:laptop'),
  },
  {
    title: '上机考试',
    desc: '查看并参加上机考试',
    path: '/my-exam',
    icon: createIconifyIcon('lucide:trophy'),
  },
  {
    title: '练习记录',
    desc: '回看历次练习与成绩',
    path: '/exam/records',
    icon: createIconifyIcon('lucide:list'),
  },
  {
    title: '上机任务统计',
    desc: '查看上机任务完成情况',
    path: '/exam/statistics',
    icon: createIconifyIcon('lucide:bar-chart-3'),
  },
  {
    title: '考试管理',
    desc: '组织与管理考试',
    path: '/exam/manage',
    icon: createIconifyIcon('lucide:calendar'),
  },
  {
    title: '文件管理',
    desc: '维护教学相关文件',
    path: '/exam/files',
    icon: createIconifyIcon('lucide:folder'),
  },
];

const studentActivityItems = activityItems.filter((item) =>
  ['/exam/list', '/my-exam', '/exam/records'].includes(item.path),
);

const teachingItems: NavItem[] = [
  {
    title: '课程管理',
    desc: '课程 / 班级 / 选课名单',
    path: '/courses/manage',
    icon: createIconifyIcon('lucide:book-marked'),
  },
  {
    title: '章节管理',
    desc: '管理课程章节结构',
    path: '/chapters',
    icon: createIconifyIcon('lucide:layers'),
  },
  {
    title: '教学统计',
    desc: '班级与课程维度统计分析',
    path: '/dashboard/teacher-stats',
    icon: createIconifyIcon('lucide:line-chart'),
  },
];

const systemItems: NavItem[] = [
  {
    title: '用户管理',
    desc: '维护平台用户账号',
    path: '/system/user',
    icon: createIconifyIcon('lucide:users'),
  },
  {
    title: '角色管理',
    desc: '配置角色与权限',
    path: '/system/role',
    icon: createIconifyIcon('lucide:user'),
  },
  {
    title: '权限管理',
    desc: '维护权限码与授权',
    path: '/system/permission',
    icon: createIconifyIcon('lucide:key'),
  },
  {
    title: '组织管理',
    desc: '维护组织字典信息',
    path: '/system/organization',
    icon: createIconifyIcon('lucide:network'),
  },
  {
    title: '菜单管理',
    desc: '配置系统菜单节点',
    path: '/system/menu',
    icon: createIconifyIcon('lucide:menu'),
  },
  {
    title: '平台监控',
    desc: '查看平台运行指标',
    path: '/admin/metrics',
    icon: createIconifyIcon('lucide:activity'),
  },
];

const navGroups = computed<NavGroup[]>(() => {
  const groups: NavGroup[] = [];
  // 未识别到角色时默认展示学习中心，避免空白页
  const showStudy = canLearn.value || roles.value.length === 0;

  if (showStudy) {
    groups.push({
      title: '学习中心',
      desc: '课程、练习与考试，一站式开展学习',
      icon: createIconifyIcon('lucide:graduation-cap'),
      items: studyItems,
    });
  }
  if (canTeach.value) {
    groups.push({
      title: '教学管理',
      desc: '课程、章节与教学统计',
      icon: createIconifyIcon('lucide:presentation'),
      items: teachingItems,
    });
  }
  if (showStudy) {
    groups.push({
      title: '课程活动',
      desc: '作业、上机练习与考试',
      icon: createIconifyIcon('lucide:calendar-check'),
      items: canTeach.value ? activityItems : studentActivityItems,
    });
  }
  if (isAdmin.value) {
    groups.push({
      title: '系统管理',
      desc: '账号、权限与平台运行维护',
      icon: createIconifyIcon('lucide:settings'),
      items: systemItems,
    });
  }

  return groups;
});
</script>

<template>
  <div class="workspace-page p-4">
    <header class="mb-6">
      <div class="flex items-center gap-3">
        <div class="workspace-page__page-icon flex h-11 w-11 items-center justify-center rounded-xl">
          <NIcon :size="24" :component="pageIcon" />
        </div>
        <div>
          <h1 class="m-0 text-xl font-semibold">工作台</h1>
          <p class="m-0 mt-1 text-sm text-gray-500">快速前往各功能模块</p>
        </div>
      </div>
    </header>

    <section v-for="group in navGroups" :key="group.title" class="mb-8">
      <div class="mb-3 flex flex-wrap items-center gap-x-2 gap-y-1">
        <div class="workspace-page__group-icon flex h-7 w-7 items-center justify-center rounded-md">
          <NIcon :size="17" :component="group.icon" />
        </div>
        <h2 class="m-0 text-base font-semibold">{{ group.title }}</h2>
        <span class="text-xs text-gray-400">{{ group.desc }}</span>
      </div>

      <NGrid cols="1 s:2 m:3 l:4" :x-gap="16" :y-gap="16">
        <NGridItem v-for="item in group.items" :key="item.path">
          <NCard
            size="small"
            class="workspace-page__card h-full cursor-pointer"
            @click="router.push(item.path)"
          >
            <div class="flex items-center gap-3">
              <div class="workspace-page__item-icon flex h-10 w-10 shrink-0 items-center justify-center rounded-lg">
                <NIcon :size="21" :component="item.icon" />
              </div>
              <div class="min-w-0">
                <div class="font-medium">{{ item.title }}</div>
                <div class="mt-0.5 truncate text-xs text-gray-400">{{ item.desc }}</div>
              </div>
            </div>
          </NCard>
        </NGridItem>
      </NGrid>
    </section>
  </div>
</template>

<style scoped>
.workspace-page__page-icon {
  background: rgba(32, 128, 240, 0.12);
  color: #2080f0;
}

.workspace-page__group-icon {
  background: rgba(32, 128, 240, 0.1);
  color: #2080f0;
}

.workspace-page__item-icon {
  background: rgba(128, 128, 128, 0.12);
  color: #2080f0;
}

.workspace-page__card {
  transition: transform 0.18s ease, box-shadow 0.18s ease, border-color 0.18s ease;
}

.workspace-page__card:hover {
  transform: translateY(-3px);
  border-color: rgba(32, 128, 240, 0.5);
  box-shadow: 0 6px 18px rgba(0, 0, 0, 0.1);
}
</style>
