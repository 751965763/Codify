import type { Router } from 'vue-router';

import { LOGIN_PATH } from '@vben/constants';
import { preferences } from '@vben/preferences';
import { useAccessStore, useUserStore } from '@vben/stores';
import { startProgress, stopProgress } from '@vben/utils';

import { accessRoutes, coreRouteNames } from '#/router/routes';
import { useAuthStore } from '#/store';
import { getAccessCodesApi } from '#/api';

import { generateAccess } from './access';

/**
 * 通用守卫配置
 * @param router
 */
function setupCommonGuard(router: Router) {
  // 记录已经加载的页面
  const loadedPaths = new Set<string>();

  router.beforeEach((to) => {
    to.meta.loaded = loadedPaths.has(to.path);

    // 页面加载进度条
    if (!to.meta.loaded && preferences.transition.progress) {
      startProgress();
    }
    return true;
  });

  router.afterEach((to) => {
    // 记录页面是否加载,如果已经加载，后续的页面切换动画等效果不在重复执行

    loadedPaths.add(to.path);

    // 关闭页面加载进度条
    if (preferences.transition.progress) {
      stopProgress();
    }
  });
}

/**
 * 权限访问守卫配置
 * @param router
 */
function setupAccessGuard(router: Router) {
  router.beforeEach(async (to) => {
    const accessStore = useAccessStore();
    const userStore = useUserStore();
    const authStore = useAuthStore();

    // V5: /login 及其子路径加入白名单（无 token 可访问，有 token 自动跳首页）
    const LOGIN_WHITELIST = [LOGIN_PATH, '/login'];
    const isLoginPath = LOGIN_WHITELIST.some(
      (p) => to.path === p || to.path.startsWith(p + '/'),
    );

    if (isLoginPath) {
      // 仅当"已登录且本次会话已成功生成过路由"时才回首页。
      // isAccessChecked 不会被持久化（刷新后重置为 false），因此可作为 token 是否"本会话内仍有效"的判据：
      // 普通浏览器中残留的失效 token 在刷新后 isAccessChecked 仍为 false，
      // 此时应允许停留在登录页重新登录，而不是被强制跳回首页触发 401 弹窗。
      if (accessStore.accessToken && accessStore.isAccessChecked) {
        return decodeURIComponent(
          (to.query?.redirect as string) ||
            preferences.app.defaultHomePath,
        );
      }
      // 清理可能残留的"登录过期"弹窗状态，避免普通窗口一进登录页就误弹"未登录或登录已过期"。
      accessStore.setLoginExpired(false);
      return true;
    }

    // accessToken 检查（在 coreRouteNames 之前，确保无 token 时所有路径都跳登录）
    if (!accessStore.accessToken) {
      if (to.meta.ignoreAccess) {
        return true;
      }
      // 内存态令牌策略（FR-02-08）：页面刷新后 accessToken 丢失，
      // 先用 HttpOnly 刷新 Cookie 静默续期一次，成功则继续本次导航
      const refreshed = await authStore.tryRefreshToken();
      if (!refreshed) {
        // 根路径不带 redirect 参数，避免登录后跳回空路径
        const isRootPath = to.path === '/' || to.path === '';
        return {
          path: LOGIN_PATH,
          query: isRootPath
            ? {}
            : { redirect: encodeURIComponent(to.fullPath) },
          replace: true,
        };
      }
    }

    // 基本路由，这些路由不需要进入权限拦截
    if (coreRouteNames.includes(to.name as string)) {
      if (to.path === LOGIN_PATH && accessStore.accessToken) {
        return decodeURIComponent(
          (to.query?.redirect as string) ||
            preferences.app.defaultHomePath,
        );
      }
      return true;
    }

    // 是否已经生成过动态路由
    if (accessStore.isAccessChecked) {
      return true;
    }

    // 生成路由表
    try {
      // 当前登录用户拥有的角色标识列表
      // 刷新页面后 accessStore.accessCodes 会丢失，必须在此重新拉取，
      // 否则 v-access 指令会因无权限码而隐藏所有受控按钮（新增/编辑等）。
      const [userInfo, accessCodes] = await Promise.all([
        userStore.userInfo || authStore.fetchUserInfo(),
        getAccessCodesApi(),
      ]);
      accessStore.setAccessCodes(accessCodes);
      const userRoles = userInfo.roles ?? [];

      // 生成菜单和路由
      const { accessibleMenus, accessibleRoutes } = await generateAccess({
        roles: userRoles,
        router,
        // 则会在菜单中显示，但是访问会被重定向到403
        routes: accessRoutes,
      });

      // 保存菜单信息和路由信息
      accessStore.setAccessMenus(accessibleMenus);
      accessStore.setAccessRoutes(accessibleRoutes);
      accessStore.setIsAccessChecked(true);
      const redirectPath = (to.query.redirect ??
        (to.path === preferences.app.defaultHomePath
          ? preferences.app.defaultHomePath
          : to.fullPath)) as string;

      return {
        ...router.resolve(decodeURIComponent(redirectPath)),
        replace: true,
      };
    } catch {
      // 路由生成失败（token 过期等），清除登录态并重定向到登录页
      accessStore.setAccessToken(null as any);
      accessStore.setIsAccessChecked(false);
      return {
        path: LOGIN_PATH,
        query: to.path === '/' || to.path === ''
          ? {}
          : { redirect: encodeURIComponent(to.fullPath) },
        replace: true,
      };
    }
  });
}

/**
 * 项目守卫配置
 * @param router
 */
function createRouterGuard(router: Router) {
  /** 通用 */
  setupCommonGuard(router);
  /** 权限访问 */
  setupAccessGuard(router);
}

export { createRouterGuard };
