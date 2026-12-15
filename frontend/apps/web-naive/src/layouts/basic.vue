<script lang="ts" setup>
import { computed, onBeforeUnmount, onMounted } from 'vue';
import { useRouter } from 'vue-router';

import { AuthenticationLoginExpiredModal } from '@vben/common-ui';
import { useWatermark } from '@vben/hooks';
import {
  BasicLayout,
  LockScreen,
  UserDropdown,
} from '@vben/layouts';
import { preferences } from '@vben/preferences';
import GlobalCourseSelect from '#/components/GlobalCourseSelect.vue';
import MessageBell from '#/components/MessageBell.vue';
import { getWatermarkConfig } from '#/api/system/watermark';
import { useAccessStore, useUserStore } from '@vben/stores';

import { $t } from '#/locales';
import { useAuthStore, useMessageStore } from '#/store';
import LoginForm from '#/views/_core/authentication/login.vue';

const router = useRouter();
const userStore = useUserStore();
const authStore = useAuthStore();
const messageStore = useMessageStore();
const accessStore = useAccessStore();
const { destroyWatermark, updateWatermark } = useWatermark();

const menus = computed(() => [
  {
    handler: () => {
      router.push({ name: 'Profile' });
    },
    icon: 'lucide:user',
    text: $t('page.auth.profile'),
  },
]);

const avatar = computed(() => {
  return userStore.userInfo?.avatar ?? preferences.app.defaultAvatar;
});

const displayName = computed(() => {
  const info = userStore.userInfo;
  return info?.realName?.trim() || info?.username || '用户';
});

async function handleLogout() {
  messageStore.$reset();
  await authStore.logout(false);
}

// ===================== 水印：从数据库加载配置并应用 =====================
async function applyWatermarkFromConfig() {
  try {
    const cfg = await getWatermarkConfig();
    if (cfg.enabled === 1) {
      const color = cfg.fontColor || 'rgba(0,0,0,0.12)';
      await updateWatermark({
        content: cfg.content || 'Codify',
        fontColor: color,
        fontSize: cfg.fontSize || '16px',
        rotate: cfg.rotate ?? 30,
        globalAlpha: cfg.globalAlpha ?? 0.25,
        layout: 'grid',
        gridLayoutOptions: {
          rows: cfg.rows ?? 2,
          cols: cfg.rows ?? 2,
          gap: [20, 20],
          matrix: [[1, 0], [0, 1]],
        },
        advancedStyle: {
          colorStops: [
            { color, offset: 0 },
            { color, offset: 1 },
          ],
          type: 'linear',
        },
      });
    } else {
      destroyWatermark();
    }
  } catch {
    // 静默失败：水印是安全特性，不应阻塞 UI
  }
}

onMounted(() => {
  applyWatermarkFromConfig();
});

// 监听管理页保存事件，实时刷新水印
window.addEventListener(
  'codify:watermark-updated',
  applyWatermarkFromConfig,
);
onBeforeUnmount(() => {
  window.removeEventListener(
    'codify:watermark-updated',
    applyWatermarkFromConfig,
  );
});
</script>

<template>
  <BasicLayout
    :avatar
    :text="displayName"
    @clear-preferences-and-logout="handleLogout"
    @logout="handleLogout"
  >
    <template #header-left-1>
      <GlobalCourseSelect />
    </template>
    <template #notification>
      <MessageBell />
    </template>
    <template #user-dropdown>
      <UserDropdown
        :avatar
        :menus
        :text="displayName"
        description=""
        tag-text="Pro"
        @clear-preferences-and-logout="handleLogout"
        @logout="handleLogout"
      />
    </template>
    <template #extra>
      <AuthenticationLoginExpiredModal
        v-model:open="accessStore.loginExpired"
        :avatar
      >
        <LoginForm />
      </AuthenticationLoginExpiredModal>
    </template>
    <template #lock-screen>
      <LockScreen :avatar @to-login="handleLogout" />
    </template>
  </BasicLayout>
</template>
