<script setup lang="ts">
/**
 * 练习提交代码回看面板：提交快照的多文件目录 + 只读代码 + HTML 预览效果。
 *
 * 数据来源（V17）：GET /exam-records/{id}/code-files、GET /exam-records/{id}/code-file。
 * 预览：把 HTML 内引用的本地 css/js 替换为快照内的文件内容后以 srcdoc 注入 iframe，
 * 沙箱隔离（不含 allow-same-origin），不依赖后端发布目录，离线可用。
 */
defineOptions({ name: 'PracticeCodeViewer' });

import type * as Monaco from 'monaco-editor';
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue';

import {
  NEmpty,
  NRadioButton,
  NRadioGroup,
  NSpin,
  NTag,
  useMessage,
} from 'naive-ui';

import {
  listPracticeCodeFiles,
  readPracticeCodeFile,
  type SnapshotFileDTO,
} from '#/api/codify/exam-record';
import { languageForFileName, monaco, setupMonaco } from '#/codify/editor/monaco';

const props = withDefaults(
  defineProps<{
    recordId: number;
    /** 面板高度（CSS 值） */
    height?: string;
    /** 没有提交代码时的提示文案 */
    emptyDescription?: string;
  }>(),
  {
    emptyDescription: '该练习记录没有提交代码',
    height: '520px',
  },
);

const message = useMessage();

const loading = ref(false);
const fileLoading = ref(false);
const files = ref<SnapshotFileDTO[]>([]);
const activePath = ref('');
const previewDoc = ref('');
const previewKey = ref(0);
const viewMode = ref<'code' | 'preview' | 'split'>('split');

const contentCache = new Map<string, string>();
const editorHost = ref<HTMLDivElement | null>(null);
let editor: Monaco.editor.IStandaloneCodeEditor | null = null;
let model: Monaco.editor.ITextModel | null = null;

const HTML_RE = /\.(?:htm|html)$/i;

function isHtml(path: string) {
  return HTML_RE.test(path);
}

const htmlFiles = computed(() => files.value.filter((file) => isHtml(file.path)));
const previewPath = computed(() =>
  isHtml(activePath.value)
    ? activePath.value
    : (htmlFiles.value[0]?.path ?? ''),
);

function formatSize(size: number) {
  return size < 1024 ? `${size} B` : `${(size / 1024).toFixed(1)} KB`;
}

function normalizePath(path: string) {
  const parts: string[] = [];
  for (const segment of path.split('/')) {
    if (!segment || segment === '.') continue;
    if (segment === '..') {
      parts.pop();
      continue;
    }
    parts.push(segment);
  }
  return parts.join('/');
}

function clearEditor() {
  model?.dispose();
  model = null;
  editor?.setModel(null);
}

async function fetchContent(path: string) {
  const cached = contentCache.get(path);
  if (cached !== undefined) return cached;
  const file = await readPracticeCodeFile(props.recordId, path);
  const content = file?.content ?? '';
  contentCache.set(path, content);
  return content;
}

/** 把 HTML 里引用的本地 css/js 内联进文档，保证多文件提交也能离线预览 */
async function buildPreview(path: string, html: string) {
  const baseDir = path.includes('/')
    ? path.slice(0, path.lastIndexOf('/') + 1)
    : '';
  const resolveLocal = (href: string) => {
    const raw = (href ?? '').trim();
    if (
      !raw ||
      raw.startsWith('#') ||
      raw.startsWith('data:') ||
      /^(?:[a-z][a-z0-9+.-]*:)?\/\//i.test(raw)
    ) {
      return null;
    }
    const clean = raw.split('?')[0]?.split('#')[0] ?? '';
    if (!clean) return null;
    const full = normalizePath(baseDir + clean);
    return files.value.some((file) => file.path === full) ? full : null;
  };

  let doc = html;

  for (const match of [...doc.matchAll(/<link\b[^>]*>/gi)]) {
    const tag = match[0];
    if (!/rel\s*=\s*["']?stylesheet["']?/i.test(tag)) continue;
    const href = /href\s*=\s*["']([^"']+)["']/i.exec(tag)?.[1];
    const target = href ? resolveLocal(href) : null;
    if (!target) continue;
    try {
      const css = await fetchContent(target);
      doc = doc.replace(tag, () => `<style>\n${css}\n</style>`);
    } catch {
      // 单个资源失败不影响整体预览
    }
  }

  for (const match of [
    ...doc.matchAll(
      /<script\b[^>]*\bsrc\s*=\s*["']([^"']+)["'][^>]*>\s*<\/script>/gi,
    ),
  ]) {
    const target = resolveLocal(match[1] ?? '');
    if (!target) continue;
    try {
      const js = await fetchContent(target);
      const safe = js.replace(/<\/script/gi, '<\\/script');
      // 注意：不能直接写出闭合的 script 标签字面量，否则会提前结束本 SFC 的 script 块
      const openTag = `<scr${'ipt'}>`;
      const closeTag = `</scr${'ipt'}>`;
      doc = doc.replace(match[0], () => `${openTag}\n${safe}\n${closeTag}`);
    } catch {
      // 同上
    }
  }

  previewDoc.value = doc;
  previewKey.value += 1;
}

async function openFile(path: string) {
  activePath.value = path;
  fileLoading.value = true;
  try {
    const content = await fetchContent(path);
    setupMonaco();
    await nextTick();
    if (!editor && editorHost.value) {
      editor = monaco.editor.create(editorHost.value, {
        automaticLayout: true,
        fontSize: 13,
        minimap: { enabled: false },
        readOnly: true,
        scrollBeyondLastLine: false,
        theme: 'vs-dark',
      });
    }
    model?.dispose();
    model = monaco.editor.createModel(content, languageForFileName(path));
    editor?.setModel(model);
    if (isHtml(path)) {
      await buildPreview(path, content);
    }
  } catch {
    message.error('文件读取失败');
  } finally {
    fileLoading.value = false;
  }
}

async function loadFiles() {
  loading.value = true;
  files.value = [];
  activePath.value = '';
  previewDoc.value = '';
  contentCache.clear();
  clearEditor();
  try {
    files.value = (await listPracticeCodeFiles(props.recordId)) ?? [];
    const initial =
      files.value.find((file) => file.path === 'index.html')?.path ??
      htmlFiles.value[0]?.path ??
      files.value[0]?.path ??
      '';
    if (initial) await openFile(initial);
    viewMode.value = htmlFiles.value.length > 0 ? 'split' : 'code';
  } catch {
    // 拦截器统一提示，面板显示空态
  } finally {
    loading.value = false;
  }
}

watch(
  () => props.recordId,
  (id) => {
    if (id) void loadFiles();
  },
  { immediate: true },
);

onBeforeUnmount(() => {
  model?.dispose();
  model = null;
  editor?.dispose();
  editor = null;
});
</script>

<template>
  <NSpin :show="loading">
    <NEmpty
      v-if="!loading && files.length === 0"
      :description="emptyDescription"
      class="py-12"
    />
    <div v-else class="flex gap-3" :style="{ height: props.height }">
      <!-- 左：提交文件清单 -->
      <div
        class="w-56 shrink-0 overflow-auto rounded border border-gray-200 p-2 dark:border-gray-700"
      >
        <div class="mb-2 flex items-center justify-between px-2 text-xs text-gray-400">
          <span>提交文件</span>
          <NTag size="tiny" :bordered="false">{{ files.length }}</NTag>
        </div>
        <button
          v-for="file in files"
          :key="file.path"
          type="button"
          class="mb-1 w-full rounded px-2 py-1.5 text-left hover:bg-gray-100 dark:hover:bg-gray-800"
          :class="{ 'bg-primary-50 text-primary-700': activePath === file.path }"
          :title="`${file.path} · ${formatSize(file.size)}`"
          @click="openFile(file.path)"
        >
          <div class="flex items-center gap-1 text-xs font-medium">
            <span class="truncate">{{ file.path.split('/').pop() }}</span>
            <NTag v-if="isHtml(file.path)" size="tiny" :bordered="false" type="success">
              HTML
            </NTag>
          </div>
          <div class="truncate font-mono text-[11px] text-gray-400">
            {{ file.path }}
          </div>
          <div class="font-mono text-[11px] text-gray-400">
            {{ formatSize(file.size) }}
          </div>
        </button>
      </div>

      <!-- 右：代码 + 预览 -->
      <div class="flex min-w-0 flex-1 flex-col gap-2">
        <div class="flex flex-wrap items-center justify-between gap-2">
          <div class="truncate font-mono text-xs text-gray-500" :title="activePath">
            {{ activePath || '—' }}
            <span v-if="previewPath && previewPath !== activePath" class="text-gray-400">
              · 预览：{{ previewPath }}
            </span>
          </div>
          <NRadioGroup
            v-model:value="viewMode"
            size="small"
            :disabled="htmlFiles.length === 0"
          >
            <NRadioButton value="split">分栏</NRadioButton>
            <NRadioButton value="code">代码</NRadioButton>
            <NRadioButton value="preview">预览</NRadioButton>
          </NRadioGroup>
        </div>

        <div class="flex min-h-0 flex-1 gap-3">
          <div
            v-show="viewMode !== 'preview'"
            class="min-w-0 flex-1 overflow-hidden rounded border border-gray-200 dark:border-gray-700"
          >
            <NSpin :show="fileLoading" class="h-full">
              <div ref="editorHost" class="h-full w-full" />
            </NSpin>
          </div>

          <div
            v-show="viewMode !== 'code'"
            class="min-w-0 flex-1 overflow-hidden rounded border border-gray-200 bg-white dark:border-gray-700"
          >
            <iframe
              v-if="previewDoc"
              :key="previewKey"
              :srcdoc="previewDoc"
              sandbox="allow-scripts allow-forms allow-modals allow-popups"
              referrerpolicy="no-referrer"
              class="h-full w-full border-0"
              title="提交代码预览"
            />
            <NEmpty
              v-else
              description="该提交没有 HTML 文件，无法生成预览"
              class="py-16"
            />
          </div>
        </div>
      </div>
    </div>
  </NSpin>
</template>
