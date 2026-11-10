/**
 * 离线注册 Iconify 图标集。
 *
 * 背景：shellforge/icons.ts 用 createIconifyIcon 包装 @iconify/vue 的 <Icon>，
 * 该组件默认会在运行时向 https://api.iconify.design 请求图标数据。
 * 内网/无外网环境下请求必然失败，导致主机卡片按钮、操作列、菜单图标全部空白。
 *
 * 这里把需要的图标集合直接打进产物并注册，图标从此不依赖外网：
 *   1. lucide 全集 —— 业务侧 99 个图标与后端 sys_menu.module_icon 全部使用 lucide 前缀；
 *   2. 框架侧用到的 3 枚非 lucide 图标（vben 侧栏折叠 ep:fold、布局世界时钟
 *      fluent-mdl2:world-clock、全局搜索 ESC 提示 mdi:keyboard-esc），
 *      独立抽取成极小的 JSON，避免把整包 ep / fluent-mdl2 / mdi 集合打进来。
 */
import { addCollection } from '@vben/icons';
import lucide from '@iconify/json/json/lucide.json';

import frameworkIcons from './iconify-framework-icons.json';

// lucide.json 来自 @iconify/json，是 Iconify 的标准 IconifyJSON 结构，
// 与 addCollection 的入参一致；此处 as any 仅用于规避 JSON 模块的宽泛类型推断。
addCollection(lucide as any);

// vben 布局自身用到的非 lucide 图标（侧栏折叠 ep:fold、世界时钟
// fluent-mdl2:world-clock、全局搜索 ESC 提示 mdi:keyboard-esc），
// 不注册的话内网环境下这几个位置会空白。
for (const collection of frameworkIcons as any[]) {
  addCollection(collection);
}
