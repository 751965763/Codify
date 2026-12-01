import type { RouteRecordRaw } from 'vue-router';

/**
 * Codify 功能 / 详情页静态路由（仅保留后端菜单里没有的路由）。
 *
 * <p>业务菜单路由（主机管理、终端管理、课程活动、系统管理、排名、学习卡片、章节管理等）
 * 已由后端 sys_menu 种子经 src/router/access.ts 的 transformMenuNodes 动态生成，
 * 并通过 routes/index.ts 里的 import.meta.glob 把本目录路由模块一并注册进 accessRoutes。
 *
 * <p>若在此处再注册这些菜单的静态副本，会导致同一 path 被注册两份、vue-router 匹配混乱，
 * 且 KeepAlive :include 按 tab.name 缓存键错位 → 多标签页「串页」。
 * 因此本文件只保留「后端菜单不存在、仅作详情/功能跳转」的路由，避免双注册。
 *
 * <p>路由文件被 routes/index.ts 通过 import.meta.glob 自动注册，无需手动挂载。
 */
const routes: RouteRecordRaw[] = [
  // 终端详情页：从「终端管理」点击某主机进入的页面（hideInMenu，不在菜单中）
  {
    meta: { title: '终端', hideInMenu: true },
    name: 'TerminalPage',
    path: '/terminal/:hostId',
    component: () => import('#/views/codify/terminal/index.vue'),
  },

  // 上机练习详情页：从「上机练习」进入做题的页面（hideInMenu，不在菜单中）
  {
    meta: { title: '练习页面', hideInMenu: true },
    name: 'ExercisePage',
    path: '/exercise/:questionId',
    component: () => import('#/views/codify/exercise/index.vue'),
  },

  // V11 考试作答页：从「上机考试」进入逐题作答的页面（hideInMenu，不在菜单中）
  // SFC name 必须为 ExamTakingPage（架构文档 §2.5 推导）
  {
    meta: { title: '考试作答', hideInMenu: true },
    name: 'ExamTakingPage',
    path: '/exam-taking/:examId',
    component: () => import('#/views/codify/exam-taking/index.vue'),
  },

  {
    meta: { title: '消息中心', hideInMenu: true, keepAlive: true },
    name: 'MessageCenter',
    path: '/message-center',
    component: () => import('#/views/codify/message-center/index.vue'),
  },

  // Sprint 2 Coding工作台：从「我的课程」点击「进入实验」进入（hideInMenu）
  // 左侧文件树 + Monaco 多文件编辑 + 右侧独立源预览 iframe + 命令栏
  {
    meta: {
      title: 'Coding工作台',
      hideInMenu: true,
      // 编辑器页面不缓存：离开时释放 Monaco 与预览 iframe 资源（FR-02-10）
      keepAlive: false,
    },
    name: 'WorkspacePage',
    path: '/workspace/:workspaceId',
    component: () => import('#/views/codify/workspace/index.vue'),
  },

  // Sprint 5 只读分享页（FR-06-10）：/s/{code} 短链路由（登录 + 四道闸校验在 API 侧）
  {
    meta: {
      title: '求助分享',
      hideInMenu: true,
      keepAlive: false,
    },
    name: 'ShareView',
    path: '/s/:code',
    component: () => import('#/views/codify/share/view.vue'),
  },
];

export default routes;
