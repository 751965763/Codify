<script setup lang="ts">
defineOptions({ name: 'DashboardWorkspace' });

/**
 * 工作台：常用重点菜单卡片导航页。
 *
 * 结构：
 * 1. 问候头部（时段问候 + 昵称 + 日期）；
 * 2. 「常用功能」大卡片置顶 —— 高频入口一屏直达，按角色裁剪；
 * 3. 「全部功能」分组小卡片 —— 完整入口补全（学习中心/教学管理/课程活动/系统管理）。
 *
 * 布局用原生 CSS grid（auto-fill + minmax），不依赖 naive-ui 断点，
 * 避免出现"每卡片独占一行"的退化排布；配色走主题变量，明暗主题均适配。
 */
import type { Component } from 'vue';

import { computed } from 'vue';
import { useRouter } from 'vue-router';

import { NIcon } from 'naive-ui';
import { createIconifyIcon } from '@vben/icons';
import { useUserStore } from '@vben/stores';

interface NavItem {
  title: string;
  desc: string;
  path: string;
  icon: Component;
  /** 常用区图标底色色系（浅底浅染，明暗主题下都可读） */
  tone?: 'blue' | 'cyan' | 'green' | 'orange' | 'rose' | 'violet';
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

const displayName = computed(
  () => userStore.userInfo?.nickname || userStore.userInfo?.username || '',
);

const greeting = computed(() => {
  const hour = new Date().getHours();
  if (hour < 6) return '夜深了';
  if (hour < 12) return '早上好';
  if (hour < 14) return '中午好';
  if (hour < 18) return '下午好';
  return '晚上好';
});

const todayText = computed(() => {
  const d = new Date();
  const week = ['日', '一', '二', '三', '四', '五', '六'][d.getDay()];
  return `${d.getFullYear()} 年 ${d.getMonth() + 1} 月 ${d.getDate()} 日 · 星期${week}`;
});

const arrowIcon = createIconifyIcon('lucide:arrow-right');

// ===================== 常用功能（大卡片，一屏直达） =====================

const featuredAll: NavItem[] = [
  {
    title: '我的课程',
    desc: '进入课程，开展学习与实训',
    path: '/courses',
    icon: createIconifyIcon('lucide:book-open'),
    tone: 'blue',
  },
  {
    title: '课程管理',
    desc: '课程 / 班级 / 选课 / 版本库',
    path: '/courses/manage',
    icon: createIconifyIcon('lucide:book-marked'),
    tone: 'violet',
  },
  {
    title: '作业管理',
    desc: '发布作业，批改与查看提交',
    path: '/assignments/manage',
    icon: createIconifyIcon('lucide:clipboard-list'),
    tone: 'green',
  },
  {
    title: '上机练习',
    desc: '进入实验环境完成练习',
    path: '/exam/list',
    icon: createIconifyIcon('lucide:laptop'),
    tone: 'cyan',
  },
  {
    title: '上机考试',
    desc: '参加考试，查看考试安排',
    path: '/my-exam',
    icon: createIconifyIcon('lucide:trophy'),
    tone: 'orange',
  },
  {
    title: '课程案例模板',
    desc: '设置学生首次进入的代码',
    path: '/course-templates',
    icon: createIconifyIcon('lucide:layout-template'),
    tone: 'rose',
  },
  {
    title: '教学统计',
    desc: '班级与课程维度分析',
    path: '/dashboard/teacher-stats',
    icon: createIconifyIcon('lucide:line-chart'),
    tone: 'blue',
  },
  {
    title: '我的求助',
    desc: '提交求助，查看教师批注',
    path: '/help-requests',
    icon: createIconifyIcon('lucide:message-circle'),
    tone: 'violet',
  },
];

const featuredAdminExtra: NavItem[] = [
  {
    title: '平台监控',
    desc: '运行指标与接口健康',
    path: '/admin/metrics',
    icon: createIconifyIcon('lucide:activity'),
    tone: 'green',
  },
];

/** 教师视角的常用入口；学生只保留学习相关。 */
const featuredItems = computed<NavItem[]>(() => {
  const teacherPaths = [
    '/courses',
    '/courses/manage',
    '/assignments/manage',
    '/exam/list',
    '/my-exam',
    '/course-templates',
    '/dashboard/teacher-stats',
    '/help-requests',
  ];
  const studentPaths = ['/courses', '/exam/list', '/my-exam', '/exam/records', '/help-requests'];
  const paths = canTeach.value ? teacherPaths : studentPaths;
  const items = featuredAll.filter((item) => paths.includes(item.path));
  return isAdmin.value ? [...items, ...featuredAdminExtra] : items;
});

// ===================== 全部功能（分组小卡片，完整入口） =====================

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
    title: '课程案例模板',
    desc: '管理学生首次进入的代码',
    path: '/course-templates',
    icon: createIconifyIcon('lucide:layout-template'),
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
      desc: '作业、模板、上机练习与考试',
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

function open(item: NavItem) {
  router.push(item.path);
}
</script>

<template>
  <div class="workspace-page p-4 pb-8">
    <!-- 问候头部 -->
    <header class="workspace-page__hero mb-6 rounded-2xl px-6 py-5">
      <div class="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 class="m-0 text-2xl font-semibold">
            {{ greeting }}{{ displayName ? `，${displayName}` : '' }}
          </h1>
          <p class="m-0 mt-1.5 text-sm opacity-70">
            {{ todayText }} · 从下面的常用入口开始今天的工作
          </p>
        </div>
        <div class="workspace-page__hero-badge text-xs opacity-80">
          Codify 教学工作台
        </div>
      </div>
    </header>

    <!-- 常用功能 -->
    <section class="mb-8">
      <div class="mb-3 flex items-baseline gap-2">
        <h2 class="m-0 text-base font-semibold">常用功能</h2>
        <span class="text-xs text-gray-400">高频入口，一屏直达</span>
      </div>
      <div class="workspace-page__featured">
        <button
          v-for="item in featuredItems"
          :key="`f-${item.path}`"
          class="workspace-page__featured-card"
          type="button"
          @click="open(item)"
        >
          <div
            class="workspace-page__featured-icon"
            :class="`is-${item.tone ?? 'blue'}`"
          >
            <NIcon :size="26" :component="item.icon" />
          </div>
          <div class="min-w-0 text-left">
            <div class="font-medium">{{ item.title }}</div>
            <div class="mt-0.5 truncate text-xs text-gray-400">{{ item.desc }}</div>
          </div>
          <NIcon class="workspace-page__arrow" :size="16" :component="arrowIcon" />
        </button>
      </div>
    </section>

    <!-- 全部功能 -->
    <section v-for="group in navGroups" :key="group.title" class="mb-8">
      <div class="mb-3 flex flex-wrap items-center gap-x-2 gap-y-1">
        <div class="workspace-page__group-icon flex h-7 w-7 items-center justify-center rounded-md">
          <NIcon :size="17" :component="group.icon" />
        </div>
        <h2 class="m-0 text-base font-semibold">{{ group.title }}</h2>
        <span class="text-xs text-gray-400">{{ group.desc }}</span>
      </div>

      <div class="workspace-page__grid">
        <button
          v-for="item in group.items"
          :key="item.path"
          class="workspace-page__card"
          type="button"
          @click="open(item)"
        >
          <div class="workspace-page__item-icon flex h-10 w-10 shrink-0 items-center justify-center rounded-lg">
            <NIcon :size="20" :component="item.icon" />
          </div>
          <div class="min-w-0">
            <div class="text-sm font-medium">{{ item.title }}</div>
            <div class="mt-0.5 truncate text-xs text-gray-400">{{ item.desc }}</div>
          </div>
        </button>
      </div>
    </section>
  </div>
</template>

<style scoped>
/* 问候头部：主题主色淡染，明暗主题通用 */
.workspace-page__hero {
  background: linear-gradient(
    135deg,
    hsl(var(--primary) / 10%),
    hsl(var(--primary) / 3%)
  );
  border: 1px solid hsl(var(--primary) / 18%);
}

.workspace-page__hero-badge {
  border: 1px dashed hsl(var(--primary) / 40%);
  border-radius: 9999px;
  padding: 4px 12px;
  white-space: nowrap;
}

/* 常用功能：大卡片，响应式网格（原生 CSS，不依赖组件库断点） */
.workspace-page__featured {
  display: grid;
  gap: 14px;
  grid-template-columns: repeat(auto-fill, minmax(240px, 1fr));
}

.workspace-page__featured-card {
  align-items: center;
  background: var(--card);
  border: 1px solid var(--border);
  border-radius: 14px;
  cursor: pointer;
  display: flex;
  gap: 14px;
  padding: 16px 18px;
  text-align: inherit;
  transition:
    transform 0.18s ease,
    box-shadow 0.18s ease,
    border-color 0.18s ease;
  width: 100%;
}

.workspace-page__featured-card:hover {
  border-color: hsl(var(--primary) / 55%);
  box-shadow: 0 10px 24px hsl(var(--primary) / 18%);
  transform: translateY(-3px);
}

.workspace-page__featured-card:hover .workspace-page__arrow {
  opacity: 1;
  transform: translateX(2px);
}

.workspace-page__arrow {
  color: hsl(var(--primary));
  flex: none;
  margin-left: auto;
  opacity: 0;
  transition: opacity 0.18s ease, transform 0.18s ease;
}

.workspace-page__featured-icon {
  align-items: center;
  border-radius: 12px;
  display: flex;
  flex: none;
  height: 48px;
  justify-content: center;
  width: 48px;
}

/* 常用卡片图标的六种色系 */
.workspace-page__featured-icon.is-blue {
  background: rgba(59, 130, 246, 0.14);
  color: #3b82f6;
}

.workspace-page__featured-icon.is-violet {
  background: rgba(139, 92, 246, 0.14);
  color: #8b5cf6;
}

.workspace-page__featured-icon.is-green {
  background: rgba(34, 197, 94, 0.14);
  color: #22c55e;
}

.workspace-page__featured-icon.is-orange {
  background: rgba(249, 115, 22, 0.14);
  color: #f97316;
}

.workspace-page__featured-icon.is-cyan {
  background: rgba(6, 182, 212, 0.14);
  color: #06b6d4;
}

.workspace-page__featured-icon.is-rose {
  background: rgba(244, 63, 94, 0.14);
  color: #f43f5e;
}

/* 分组小卡片：同样的原生网格 */
.workspace-page__grid {
  display: grid;
  gap: 12px;
  grid-template-columns: repeat(auto-fill, minmax(210px, 1fr));
}

.workspace-page__card {
  align-items: center;
  background: var(--card);
  border: 1px solid var(--border);
  border-radius: 12px;
  cursor: pointer;
  display: flex;
  gap: 12px;
  padding: 12px 14px;
  text-align: inherit;
  transition:
    transform 0.16s ease,
    border-color 0.16s ease,
    box-shadow 0.16s ease;
  width: 100%;
}

.workspace-page__card:hover {
  border-color: hsl(var(--primary) / 50%);
  box-shadow: 0 6px 16px rgba(0, 0, 0, 0.1);
  transform: translateY(-2px);
}

.workspace-page__item-icon {
  background: hsl(var(--primary) / 12%);
  color: hsl(var(--primary));
}

.workspace-page__group-icon {
  background: hsl(var(--primary) / 12%);
  color: hsl(var(--primary));
}
</style>
