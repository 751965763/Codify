<script setup lang="ts">
/**
 * 作业附件预览（V1.3）。
 *
 * 纯前端渲染，零服务端转换：
 *  - DOCX：docx-preview 解包 OOXML 渲染到容器（复杂排版可能与 Word 有差异）
 *  - XLSX / XLS：SheetJS 解析成表格，按工作表分页
 *  - PPTX：JSZip 解包幻灯片，渲染段落文字与内嵌图片
 *  - DOC / PPT：OLE 复合文档文本级抽取（只保证文字可读）
 *  - PDF / 图片：鉴权取 Blob 后走 object URL
 *  - Markdown：marked 渲染后放进 sandbox 无脚本 iframe
 *  - TXT：按 UTF-8 读取纯文本
 *  - 其余类型：只提供下载
 */
import { computed, onBeforeUnmount, ref, watch } from 'vue';

import { marked } from 'marked';
import {
  NButton,
  NEmpty,
  NModal,
  NSpin,
  NTabPane,
  NTabs,
  NTag,
} from 'naive-ui';

import {
  attachmentApi,
  type AttachmentApi,
  formatAttachmentSize,
} from '#/api/codify/attachment';
import {
  extractLegacyText,
  renderSlides,
  renderSpreadsheet,
  type SheetRender,
  type SlideRender,
} from '#/utils/office-preview';

const props = withDefaults(
  defineProps<{
    items: AttachmentApi.Attachment[];
    show: boolean;
    title?: string;
  }>(),
  { title: '附件预览' },
);
const emit = defineEmits<{ (e: 'update:show', v: boolean): void }>();

/** 渲染器种类；按扩展名判定，历史数据（只有 previewKind）走兜底分支 */
type Renderer =
  | 'DOCX'
  | 'IMAGE'
  | 'LEGACY'
  | 'MARKDOWN'
  | 'OTHER'
  | 'PDF'
  | 'SHEET'
  | 'SLIDES'
  | 'TEXT';

const activeId = ref<null | number>(null);
const loading = ref(false);
const error = ref('');
const objectUrl = ref('');
const textContent = ref('');
const mdDoc = ref('');
const docxContainer = ref<HTMLElement | null>(null);
const sheets = ref<SheetRender[]>([]);
const activeSheet = ref('');
const slides = ref<SlideRender[]>([]);
const legacyText = ref('');

const active = computed(
  () => props.items.find((item) => item.id === activeId.value) ?? null,
);

/**
 * 渲染器判定以扩展名为准。
 *
 * 后端 previewKind 在附件入库时写入，早期版本把 xlsx / pptx / doc / ppt 一律记成
 * OTHER，直接按它分支会让历史附件仍然无法预览，所以这里优先看扩展名。
 */
function rendererOf(item: AttachmentApi.Attachment): Renderer {
  const extension = (item.extension ?? '').toLowerCase();
  switch (extension) {
    case 'docx': {
      return 'DOCX';
    }
    case 'xls':
    case 'xlsx': {
      return 'SHEET';
    }
    case 'pptx': {
      return 'SLIDES';
    }
    case 'doc':
    case 'ppt': {
      return 'LEGACY';
    }
    case 'pdf': {
      return 'PDF';
    }
    case 'gif':
    case 'jpeg':
    case 'jpg':
    case 'png':
    case 'webp': {
      return 'IMAGE';
    }
    case 'markdown':
    case 'md': {
      return 'MARKDOWN';
    }
    case 'txt': {
      return 'TEXT';
    }
    default: {
      const kind = item.previewKind;
      if (
        kind === 'DOCX' ||
        kind === 'IMAGE' ||
        kind === 'MARKDOWN' ||
        kind === 'PDF' ||
        kind === 'TEXT'
      ) {
        return kind;
      }
      return 'OTHER';
    }
  }
}

const renderer = computed<Renderer>(() =>
  active.value ? rendererOf(active.value) : 'OTHER',
);

function releaseUrl() {
  if (objectUrl.value) {
    URL.revokeObjectURL(objectUrl.value);
    objectUrl.value = '';
  }
  for (const slide of slides.value) {
    for (const url of slide.images) URL.revokeObjectURL(url);
  }
}

function resetContent() {
  releaseUrl();
  textContent.value = '';
  mdDoc.value = '';
  error.value = '';
  sheets.value = [];
  activeSheet.value = '';
  slides.value = [];
  legacyText.value = '';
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
    switch (rendererOf(item)) {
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
      case 'LEGACY': {
        legacyText.value = await extractLegacyText(
          blob,
          (item.extension ?? '').toLowerCase(),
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
      case 'SHEET': {
        const rendered = await renderSpreadsheet(blob);
        sheets.value = rendered;
        activeSheet.value = rendered[0]?.name ?? '';
        break;
      }
      case 'SLIDES': {
        slides.value = await renderSlides(blob);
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
              v-show="renderer === 'DOCX' && !error"
              ref="docxContainer"
              class="docx-preview-host p-2"
            />

            <div
              v-if="renderer === 'PDF' && objectUrl"
              class="h-full"
              :style="{ height: 'calc(72vh - 42px)' }"
            >
              <iframe :src="objectUrl" class="h-full w-full border-0" title="PDF 预览" />
            </div>

            <div
              v-if="renderer === 'IMAGE' && objectUrl"
              class="flex h-full items-start justify-center p-4"
            >
              <img :src="objectUrl" class="max-h-full max-w-full" alt="附件图片" />
            </div>

            <iframe
              v-if="renderer === 'MARKDOWN' && mdDoc"
              :srcdoc="mdDoc"
              sandbox=""
              class="border-0"
              :style="{ width: '100%', height: 'calc(72vh - 42px)' }"
              title="Markdown 预览"
            />

            <pre
              v-if="renderer === 'TEXT'"
              class="m-0 overflow-auto p-4 text-xs whitespace-pre-wrap"
              :style="{ height: 'calc(72vh - 42px)' }"
              >{{ textContent }}</pre
            >

            <!-- XLSX / XLS：按工作表分页 -->
            <div v-if="renderer === 'SHEET' && !error" class="p-3">
              <NEmpty
                v-if="sheets.length === 0"
                description="工作簿内没有可显示的数据"
              />
              <NTabs
                v-else-if="sheets.length > 1"
                v-model:value="activeSheet"
                size="small"
                type="line"
              >
                <NTabPane
                  v-for="sheet in sheets"
                  :key="sheet.name"
                  :name="sheet.name"
                  :tab="sheet.name"
                >
                  <div class="sheet-host overflow-auto" v-html="sheet.html"></div>
                </NTabPane>
              </NTabs>
              <div
                v-else
                class="sheet-host overflow-auto"
                v-html="sheets[0]?.html ?? ''"
              ></div>
            </div>

            <!-- PPTX：逐页文字 + 内嵌图片 -->
            <div v-if="renderer === 'SLIDES' && !error" class="space-y-3 p-4">
              <NEmpty
                v-if="slides.length === 0"
                description="演示文稿内没有可显示的幻灯片"
              />
              <div
                v-for="slide in slides"
                :key="slide.index"
                class="rounded-lg border border-gray-200 p-4 dark:border-gray-700"
              >
                <div class="mb-2 text-xs text-gray-400">
                  第 {{ slide.index }} 页
                </div>
                <p
                  v-for="(paragraph, pIndex) in slide.paragraphs"
                  :key="`p-${pIndex}`"
                  class="mb-1 text-sm leading-relaxed"
                >
                  {{ paragraph }}
                </p>
                <img
                  v-for="(image, iIndex) in slide.images"
                  :key="`i-${iIndex}`"
                  :src="image"
                  class="mt-2 max-w-full"
                  alt="幻灯片图片"
                />
                <div
                  v-if="slide.paragraphs.length === 0 && slide.images.length === 0"
                  class="text-xs text-gray-400"
                >
                  本页没有可提取的文字或图片
                </div>
              </div>
            </div>

            <!-- DOC / PPT：旧版二进制，只做文本级抽取 -->
            <div v-if="renderer === 'LEGACY' && !error" class="p-4">
              <div
                class="mb-3 rounded border border-amber-200 bg-amber-50 px-3 py-2 text-xs leading-relaxed text-amber-700 dark:border-amber-700/40 dark:bg-amber-900/20 dark:text-amber-300"
              >
                .{{ active.extension }} 是旧版二进制格式，浏览器内只能提取文字，
                排版、图片与表格会丢失。需要完整效果请下载原件，或用 Office
                另存为 .docx / .pptx 后重新上传。
              </div>
              <pre class="m-0 text-sm leading-relaxed whitespace-pre-wrap">{{
                legacyText || '（未提取到可读文字）'
              }}</pre>
            </div>

            <div v-if="renderer === 'OTHER'" class="p-8 text-sm text-gray-500">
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

.sheet-host :deep(table) {
  border-collapse: collapse;
  font-size: 13px;
}

.sheet-host :deep(td),
.sheet-host :deep(th) {
  border: 1px solid #e5e7eb;
  padding: 4px 10px;
  white-space: nowrap;
}

.sheet-host :deep(tr:first-child td) {
  background: #f9fafb;
  font-weight: 500;
}

.dark .sheet-host :deep(td),
.dark .sheet-host :deep(th) {
  border-color: #374151;
}

.dark .sheet-host :deep(tr:first-child td) {
  background: #1f2937;
}
</style>
