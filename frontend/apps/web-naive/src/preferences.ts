import {
  defineOverridesPreferences,
} from '@vben/preferences';

/**
 * @description 项目配置文件
 * 只需要覆盖项目中的一部分配置，不需要的配置不用覆盖，会自动使用默认配置
 * !!! 更改配置后请清空缓存，否则可能不生效
 */
export const overridesPreferences = defineOverridesPreferences({
  // overrides
  app: {
    name: import.meta.env.VITE_APP_TITLE,
    // 前端鉴权模式：菜单/路由按 meta.authority（角色）在前端过滤，
    // 按钮按权限码使用 v-access 指令细粒度控制。
    accessMode: 'backend',
    authPageLayout: 'panel-center',
    // Sa-Token JWT：30 分钟访问令牌（内存态）+ HttpOnly 刷新 Cookie（FR-01-02 / FR-02-08）
    enableRefreshToken: true,
    // 登录后落地页：「我的课程」对所有角色可见（学生选课 / 教师任课 / 超管全部），
    // 避免落进学生无权限的 Dashboard 子页面导致 404。
    defaultHomePath: '/courses',
    // 教学系统面向国内师生，固定中文界面（历史缓存中的语言由 main.ts 统一回落）
    locale: 'zh-CN',
  },
  widget: {
    notification: true,
    notificationButtonPosition: 'header',
    // 中文单语：不显示语言切换入口（登录页工具栏、顶栏、用户下拉均隐藏）
    languageToggle: false,
    languageToggleButtonPosition: 'header',
  },
  logo: {
    enable: true,
    showText: true,
    // 品牌图标：菱形九宫格（与浏览器 favicon 同一份资源）
    source: '/favicon.svg',
    sourceDark: '/favicon.svg',
  },
  copyright: {
    companyName: 'Codify',
    companySiteLink: '',
    date: '2026',
    enable: true,
    icp: '',
    icpLink: '',
    settingShow: true,
  },
});
