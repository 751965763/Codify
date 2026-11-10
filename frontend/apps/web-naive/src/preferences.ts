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
    // 后端使用 Sa-Token JWT，令牌不过期（无 refresh 端点），关闭前端刷新逻辑。
    enableRefreshToken: false,
    // 登录后落地页：打开首页即见真实数据看板（主机/练习会话/卡片/组织统计 + 排名 Top5）。
    defaultHomePath: '/dashboard/analytics',
  },
  widget: {
    // 关闭顶栏通知铃铛（本项目无站内通知功能）
    notification: false,
  },
  logo: {
    enable: true,
    showText: true,
    // 不使用外部 logo 图片，仅显示项目名称文字
    source: '',
  },
  copyright: {
    companyName: 'ShellForge',
    companySiteLink: '',
    date: '2026',
    enable: true,
    icp: '',
    icpLink: '',
    settingShow: true,
  },
});
