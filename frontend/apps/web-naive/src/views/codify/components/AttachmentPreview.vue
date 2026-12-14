<script setup lang="ts">
/**
 * 作业附件预览（V1.3）。
 *
 * 纯前端渲染，零服务端转换：
 *  - DOCX：docx-preview 解包 OOXML 渲染到容器（复杂排版可能与 Word 有差异）
 *  - PDF / 图片：鉴权取 Blob 后走 object URL
 *  - Markdown：marked 渲染后放进 sandbox 无脚本 iframe
 *  - TXT：按 UTF-8 读取纯文本
 *  - 其余类型（.doc/.ppt/.xls 等）：只提供下载
 */
import { computed, onBeforeUnmount, ref, watch } from 'vue';

import { marked } from 'marked';
import { NButton, NEmpty, NModal, NSpin, NTag } from 'naive-ui';

import {
  attachmentApi,
  type AttachmentApi,
  formatAttachmentSize,
} from '#/api/codify/attachment';

const props = withDefaults(
  defineProps<{
    items: AttachmentApi.Attachment[];
    show: boolean;
    title?: string;
  }>(),
  { title: '附件预览' },
);
const emit = defineEmits<{ (e: 'update:show', v: boolean): void }>();

const activeId = ref<null | number>(null);
const loading = ref(false);
const error = ref('');
const objectUrl = ref('');
const textContent = ref('');
const mdDoc = ref('');
const docxContainer = ref<HTMLElement | null>(null);

const active = computed(
  () => props.items.find((item) => item.id === activeId.value) ?? null,
);

function releaseUrl() {
  if (objectUrl.value) {
    URL.revokeObjectURL(objectUrl.value);
    objectUrl.value = '';
  }
}

function resetContent() {
  releaseUrl();
  textContent.value = '';
  mdDoc.value = '';
  error.value = '';
  if (docxContainer.value) docxContainer.value.innerHTML = '';
}

async function renderDocx(blob: Blob) {
  const { renderAsync } = await import('docx-preview');
  if (!docxContainer.value) return;
  docxContainer.value.innerHTML = '';
  await renderAsync(blob, docxContainer.value, undefined, {
    breakPages: true,
    ignoreFonts: false,
    inWrapper: true,
    renderFooters: true,
    renderFootnotes: true,
    renderHeaders: true,
    useBase64URL: true,
  });
}

async function load(item: AttachmentApi.Attachment) {
  resetContent();
  loading.value = true;
  let blob: Blob;
  // 取流失败（网络/权限/文件缺失）与渲染失败要分开提示，否则教师无法判断该下载还是重试
  try {
    blob = await attachmentApi.file(item.id);
  } catch {
    error.value = '附件下载失败，可能文件已丢失或无访问权限';
    loading.value = false;
    return;
  }
  try {
    switch (item.previewKind) {
      case 'DOCX': {
        await renderDocx(blob);
        break;
      }
      case 'IMAGE': {
        objectUrl.value = URL.createObjectURL(
          new Blob([blob], { type: blob.type || 'image/png' }),
        );
        break;
      }
      case 'MARKDOWN': {
        const html = (await marked.parse(await blob.text())) as string;
        mdDoc.value = markdownDocument(html);
        break;
      }
      case 'PDF': {
        objectUrl.value = URL.createObjectURL(
          new Blob([blob], { type: 'application/pdf' }),
        );
        break;
      }
      case 'TEXT': {
        textContent.value = await blob.text();
        break;
      }
      default: {
        // OTHER：只下载，不预览
        break;
      }
    }
  } catch {
    error.value = `该 ${item.extension.toUpperCase()} 文件浏览器渲染失败，请点击右上角「下载原件」用本地软件查看`;
  } finally {
    loading.value = false;
  }
}

function markdownDocument(html: string) {
  return `<!doctype html><html><head><meta charset="utf-8"/>
<style>
body{margin:0;padding:18px 22px;font:14px/1.75 -apple-system,"Segoe UI",system-ui,sans-serif;color:#262626;word-break:break-word}
h1,h2,h3{line-height:1.35;margin:1.2em 0 .6em}
h1{font-size:22px}h2{font-size:18px}h3{font-size:16px}
img{max-width:100%}
pre{background:#f6f8fa;padding:12px;border-radius:6px;overflow:auto}
code{background:#f6f8fa;padding:1px 4px;border-radius:4px;font-size:13px}
table{border-collapse:collapse}td,th{border:1px solid #ddd;padding:6px 10px}
blockquote{margin:0;padding-left:12px;border-left:3px solid #ddd;color:#666}
</style></head><body>${html}</body></html>`;
}

/**
 * 打开弹窗时选中第一份；同一弹窗内切换到另一条提交时 items 会整体替换，
 * 此时 activeId 仍是旧提交的附件 id，必须重置，否则右侧一片空白。
 */
watch(
  () => (props.show ? props.items.map((item) => item.id).join(',') : ''),
  (key) => {
    if (!key) {
      activeId.value = null;
      resetContent();
      return;
    }
    const first = props.items[0];
    if (!first) return;
    if (activeId.value === first.id) {
      void load(first);
    } else {
      activeId.value = first.id;
    }
  },
  { immediate: true },
);

// 左侧列表点击
watch(activeId, (id) => {
  const item = props.items.find((row) => row.id === id);
  if (item && props.show) void load(item);
});

onBeforeUnmount(releaseUrl);
</script>

<template>
  <NModal
    :show="show"
    preset="card"
    :style="{ width: '960px' }"
    :title="title"
    content-style="padding: 0"
    @update:show="emit('update:show', $event)"
  >
    <div class="flex" :style="{ height: '72vh' }">
      <div
        class="w-64 shrink-0 overflow-auto border-r border-gray-200 p-2 dark:border-gray-700"
      >
        <NEmpty v-if="items.length === 0" size="small" description="没有附件" />
        <div
          v-for="item in items"
          :key="item.id"
          class="mb-1 cursor-pointer rounded px-2 py-2 text-sm"
          :class="
            item.id === activeId
              ? 'bg-primary-50 text-primary dark:bg-gray-700'
              : 'hover:bg-gray-100 dark:hover:bg-gray-800'
          "
          @click="activeId = item.id"
        >
          <div class="truncate" :title="item.fileName">{{ item.fileName }}</div>
          <div class="mt-1 flex items-center gap-1 text-xs text-gray-500">
            <NTag size="tiny" :bordered="false">
              {{ item.extension.toUpperCase() }}
            </NTag>
            <span>{{ formatAttachmentSize(item.sizeBytes) }}</span>
          </div>
        </div>
      </div>

      <div class="min-w-0 flex-1 overflow-auto">
        <NSpin :show="loading" class="h-full">
          <div v-if="!active" class="p-8">
            <NEmpty description="选择左侧附件查看内容" />
          </div>
          <template v-else>
            <div
              class="flex items-center justify-between border-b border-gray-200 px-4 py-2 text-xs text-gray-500 dark:border-gray-700"
            >
              <span class="truncate">{{ active.fileName }}</span>
              <NButton size="tiny" @click="attachmentApi.download(active)">
                下载原件
              </NButton>
            </div>

            <div v-if="error" class="p-6 text-sm text-red-500">{{ error }}</div>

            <!-- DOCX 渲染容器 -->
            <div
              v-show="active.previewKind === 'DOCX' && !error"
              ref="docxContainer"
              class="docx-preview-host p-2"
            />

            <div
              v-if="active.previewKind === 'PDF' && objectUrl"
              class="h-full"
              :style="{ height: 'calc(72vh - 42px)' }"
            >
              <iframe :src="objectUrl" class="h-full w-full border-0" title="PDF 预览" />
            </div>

            <div
              v-if="active.previewKind === 'IMAGE' && objectUrl"
              class="flex h-full items-start justify-center p-4"
            >
              <img :src="objectUrl" class="max-h-full max-w-full" alt="附件图片" />
            </div>

            <iframe
              v-if="active.previewKind === 'MARKDOWN' && mdDoc"
              :srcdoc="mdDoc"
              sandbox=""
              class="border-0"
              :style="{ width: '100%', height: 'calc(72vh - 42px)' }"
              title="Markdown 预览"
            />

            <pre
              v-if="active.previewKind === 'TEXT'"
              class="m-0 overflow-auto p-4 text-xs whitespace-pre-wrap"
              :style="{ height: 'calc(72vh - 42px)' }"
              >{{ textContent }}</pre
            >

            <div
              v-if="active.previewKind === 'OTHER'"
              class="p-8 text-sm text-gray-500"
            >
              该类型（.{{ active.extension }}）不支持浏览器内预览，请点击右上角“下载原件”用本地软件打开。
            </div>
          </template>
        </NSpin>
      </div>
    </div>

    <div class="px-4 py-2 text-xs text-gray-400">
      浏览器渲染结果可能与原文件存在排版差异，成绩相关请以下载原件为准。
    </div>
  </NModal>
</template>

<style scoped>
.docx-preview-host :deep(.docx-wrapper) {
  background: transparent;
  padding: 8px 0;
}
</style>
