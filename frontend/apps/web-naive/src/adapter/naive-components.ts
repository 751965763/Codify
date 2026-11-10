/**
 * 全局注册 naive-ui 组件，使模板中的原始标签（<n-button> / <n-data-table> 等）
 * 能被 Vue 解析为对应组件。
 *
 * 背景：antd → naive 迁移后，各页面模板使用了 <n-button>、<n-input>、
 * <n-data-table> 等原始 naive-ui 标签，但 <script setup> 未手动 import 这些组件。
 * 而 @vben/adapter 只注册了 Vben 包装名（Input/Select/Button 等），并不注册
 * 原始 N 前缀名，导致 Vue 把 <n-xxx> 当作未知自定义元素，只渲染 slot 文本。
 *
 * 方案：在此将所有 naive-ui 以 `N` 开头的导出（组件 / Provider）注册为 Vue 全局
 * 组件，模板 <n-button> 会按 PascalCase 匹配全局组件 `NButton`。
 *
 * 兼容说明：使用 `import * as NaiveUI from 'naive-ui'`（命名空间导入）而非具名导入。
 * Rolldown 对 naive-ui 根入口多级 `export *` 转发下的具名导出（如 NOption、
 * NSegmented）静态推断严格，会报 MISSING_EXPORT；命名空间导入不受该静态检查
 * 限制，运行时仍能从合并导出中取到全部组件，从而完整、稳定地注册。
 */
import * as NaiveUI from 'naive-ui';

import type { App } from 'vue';

/**
 * 将 naive-ui 全部组件 / Provider 注册为 Vue 全局组件。
 * @param app Vue 应用实例
 */
export function setupNaiveGlobalComponents(app: App): void {
  for (const [name, comp] of Object.entries(NaiveUI)) {
    // 只注册以 N 开头的组件 / Provider（naive-ui 组件均以此命名约定），
    // 跳过 composables（useXxx）、工具函数（create/install）等非组件导出。
    if (!name.startsWith('N')) {
      continue;
    }
    if (comp && typeof comp === 'object') {
      app.component(name, comp as any);
    }
  }
}
