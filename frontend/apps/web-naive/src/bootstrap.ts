import { createApp, watch, watchEffect } from 'vue';

import { registerAccessDirective } from '@vben/access';
import { registerLoadingDirective } from '@vben/common-ui';
import { preferences } from '@vben/preferences';
import { initStores, useUserStore } from '@vben/stores';
import '@vben/styles';
import '@vben/styles/naive';

import './styles/codify.css';

import { useTitle } from '@vueuse/core';

import { $t, setupI18n } from '#/locales';

// ---- 强制预加载 naive-ui 关键组件，确保 CSS-in-JS 尽早注入 ----
// 解决多数页面（除首屏主机列表外）按钮/表格无样式问题
import './preload-naive';

// 离线图标集：必须在任何图标渲染前注册，否则图标会走外网 CDN 请求
import './icons-offline';

import { initComponentAdapter } from './adapter/component';
import { setupNaiveGlobalComponents } from './adapter/naive-components';
import { initSetupVbenForm } from './adapter/form';
import { createWatermark } from './utils/watermark';
import App from './app.vue';
import { router } from './router';

async function bootstrap(namespace: string) {
  // 初始化组件适配器
  await initComponentAdapter();

  // 初始化表单组件
  await initSetupVbenForm();

  // // 设置弹窗的默认配置
  // setDefaultModalProps({
  //   fullscreenButton: false,
  // });
  // // 设置抽屉的默认配置
  // setDefaultDrawerProps({
  //   // zIndex: 2000,
  // });

  const app = createApp(App);

  // 注册v-loading指令
  registerLoadingDirective(app, {
    loading: 'loading', // 在这里可以自定义指令名称,也可以明确提供false表示不注册这个指令
    spinning: 'spinning',
  });

  // 国际化 i18n 配置
  await setupI18n(app);

  // 配置 pinia-tore
  await initStores(app, { namespace });

  // 安装权限指令
  registerAccessDirective(app);

  // 初始化 tippy
  const { initTippy } = await import('@vben/common-ui/es/tippy');
  initTippy(app);

  // 配置路由及路由守卫
  app.use(router);

  // 全局注册 naive-ui 组件，使模板 <n-button> 等原始标签可被正确解析
  setupNaiveGlobalComponents(app);

  // 配置Motion插件
  const { MotionPlugin } = await import('@vben/plugins/motion');
  app.use(MotionPlugin);

  // 动态更新标题
  watchEffect(() => {
    if (preferences.app.dynamicTitle) {
      const routeTitle = router.currentRoute.value.meta?.title;
      const pageTitle =
        (routeTitle ? `${$t(routeTitle)} - ` : '') + preferences.app.name;
      useTitle(pageTitle);
    }
  });

  // V6: Inject theme color CSS variable (linked to preferences.theme)
  watchEffect(() => {
    const colorPrimary = preferences.theme?.colorPrimary || '#1677ff';
    document.documentElement.style.setProperty('--codify-primary-color', colorPrimary);
  });

  app.mount('#app');

  // Initialize system watermark after auth completes
  const userStore = useUserStore();
  const stopWatermarkWatch = watch(
    () => userStore.userInfo?.username,
    (username) => {
      if (username) {
        createWatermark(username, userStore.userInfo?.realName);
        stopWatermarkWatch();
      }
    },
    { immediate: true },
  );
}

export { bootstrap };
