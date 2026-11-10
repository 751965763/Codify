<script lang="ts" setup>
defineOptions({ name: 'DashboardWorkspace' });
import type {
  WorkbenchQuickNavItem,
} from '@vben/common-ui';

import { useRouter } from 'vue-router';

import {
  WorkbenchHeader,
  WorkbenchQuickNav,
} from '@vben/common-ui';
import { preferences } from '@vben/preferences';
import { useUserStore } from '@vben/stores';
import { openWindow } from '@vben/utils';

const userStore = useUserStore();

// 快捷导航：ShellForge 核心功能入口
const quickNavItems: WorkbenchQuickNavItem[] = [
  {
    color: '#3fb27f',
    icon: 'lucide:play-circle',
    title: '上机练习',
    url: '/exam/list',
  },
  {
    color: '#1fdaca',
    icon: 'lucide:book-open',
    title: '学习卡片',
    url: '/cards',
  },
  {
    color: '#e18525',
    icon: 'lucide:server',
    title: '主机列表',
    url: '/hosts',
  },
  {
    color: '#bf0c2c',
    icon: 'lucide:trophy',
    title: '排行榜',
    url: '/rank',
  },
  {
    color: '#00d8ff',
    icon: 'lucide:terminal',
    title: '终端管理',
    url: '/terminal-manage',
  },
  {
    color: '#4daf1bc9',
    icon: 'lucide:bar-chart-3',
    title: '分析页',
    url: '/dashboard/analytics',
  },
];

const router = useRouter();

function navTo(nav: WorkbenchQuickNavItem) {
  if (nav.url?.startsWith('http')) {
    openWindow(nav.url);
    return;
  }
  if (nav.url?.startsWith('/')) {
    router.push(nav.url).catch((error) => {
      console.error('Navigation failed:', error);
    });
  } else {
    console.warn(`Unknown URL for navigation item: ${nav.title} -> ${nav.url}`);
  }
}
</script>

<template>
  <div class="p-5">
    <WorkbenchHeader
      :avatar="userStore.userInfo?.avatar || preferences.app.defaultAvatar"
    >
      <template #title>
        早安, {{ userStore.userInfo?.realName }}, 开始您一天的学习吧！
      </template>
      <template #description> ShellForge — 运维学习与练习平台 </template>
      <!-- 覆盖组件默认的「待办/项目/团队」演示数字块（传入空 slot 即不渲染默认内容） -->
      <template #actions></template>
    </WorkbenchHeader>

    <div class="mt-5">
      <WorkbenchQuickNav
        :items="quickNavItems"
        title="快捷导航"
        @click="navTo"
      />
    </div>
  </div>
</template>
