/**
 * Monaco Editor 引导模块（Sprint 0 PoC 验证产物，Sprint 2 编辑器复用）。
 *
 * 关键点（对应开发计划 P-05 风险）：
 * - worker 通过 Vite `?worker` 导入内联打包，不经 CDN，断外网可用；
 *   Monorepo/Vite 下无需手写路径拼接，规避 worker 路径配置失败这一 Sprint 2 最大风险。
 * - .vue 单文件组件注册为 html 语言模式（模板/样式高亮，FR-03-02 P1 口径，
 *   桌面级 Volar 智能补全不做承诺，见需求说明书 R-06）。
 * - Emmet 缩写展开走 emmet-monaco-es（FR-03-03）。
 */
import type * as Monaco from 'monaco-editor';
import * as monaco from 'monaco-editor';
import editorWorker from 'monaco-editor/esm/vs/editor/editor.worker?worker';
import cssWorker from 'monaco-editor/esm/vs/language/css/css.worker?worker';
import htmlWorker from 'monaco-editor/esm/vs/language/html/html.worker?worker';
import jsonWorker from 'monaco-editor/esm/vs/language/json/json.worker?worker';
import tsWorker from 'monaco-editor/esm/vs/language/typescript/ts.worker?worker';
import { emmetHTML, emmetCSS } from 'emmet-monaco-es';

let initialized = false;

function setupWorkers() {
  (self as unknown as { MonacoEnvironment: Monaco.Environment }).MonacoEnvironment = {
    getWorker(_workerId: string, label: string) {
      switch (label) {
        case 'json': {
          return new jsonWorker();
        }
        case 'css':
        case 'scss':
        case 'less': {
          return new cssWorker();
        }
        case 'html':
        case 'handlebars':
        case 'razor': {
          return new htmlWorker();
        }
        case 'typescript':
        case 'javascript': {
          return new tsWorker();
        }
        default: {
          return new editorWorker();
        }
      }
    },
  };
}

/** 初始化 Monaco（幂等）：worker 装配 + Emmet。 */
export function setupMonaco(): typeof monaco {
  if (initialized) {
    return monaco;
  }
  initialized = true;
  setupWorkers();

  // Emmet 缩写展开：HTML 与 CSS（FR-03-03）；.vue 按 html 语言建模，同样生效
  emmetHTML(monaco, ['html']);
  emmetCSS(monaco, ['css', 'scss', 'less']);
  return monaco;
}

/** 由文件名推断 Monaco 语言 id（.vue 按 html 模式高亮，见 R-06 口径）。 */
export function languageForFileName(name: string): string {
  const lower = name.toLowerCase();
  if (lower.endsWith('.vue')) return 'html';
  if (lower.endsWith('.html') || lower.endsWith('.htm')) return 'html';
  if (lower.endsWith('.css')) return 'css';
  if (lower.endsWith('.scss')) return 'scss';
  if (lower.endsWith('.less')) return 'less';
  if (lower.endsWith('.js') || lower.endsWith('.mjs')) return 'javascript';
  if (lower.endsWith('.ts') || lower.endsWith('.tsx')) return 'typescript';
  if (lower.endsWith('.jsx')) return 'javascript';
  if (lower.endsWith('.json')) return 'json';
  if (lower.endsWith('.md')) return 'markdown';
  return 'plaintext';
}

export { monaco };
export type { Monaco };
