<script setup lang="ts">
/**
 * Markdown 编辑器（左编辑 + 右预览双栏）。
 *
 * <p>用于作业说明等需要图文混排的输入：支持 Markdown 语法、工具栏快捷插入、
 * 图片上传（按钮 / 粘贴 / 拖入），右侧实时预览渲染结果。</p>
 */
import { computed, ref } from 'vue';

import {
  NButton,
  NIcon,
  NInput,
  NRadioButton,
  NRadioGroup,
  NTooltip,
  NUpload,
  useMessage,
} from 'naive-ui';

import { requestClient } from '#/api/request';
import {
  IMAGE_UPLOAD_TYPE_HINT,
  SUPPORTED_IMAGE_ACCEPT,
  isSupportedImageFile,
} from '#/utils/image-upload';
import { countMarkdownImages, renderMarkdown } from '#/utils/markdown';
import { ImageIcon, LinkIcon } from '#/views/codify/icons';

const props = withDefaults(
  defineProps<{
    /** 编辑器高度（行数），左右两栏保持一致 */
    rows?: number;
    modelValue?: string;
    placeholder?: string;
  }>(),
  {
    rows: 12,
    modelValue: '',
    placeholder: '支持 Markdown 语法，可直接粘贴或拖入图片',
  },
);

const emit = defineEmits<{ (e: 'update:modelValue', value: string): void }>();

const message = useMessage();

/** split = 左编辑右预览；edit / preview = 单栏 */
const mode = ref<'edit' | 'preview' | 'split'>('split');
const textareaWrap = ref<HTMLElement | null>(null);
const uploading = ref(false);
const dragging = ref(false);

const value = computed({
  get: () => props.modelValue ?? '',
  set: (next: string) => emit('update:modelValue', next),
});

const html = computed(() => renderMarkdown(value.value));
const imageCount = computed(() => countMarkdownImages(value.value));

function getTextarea(): HTMLTextAreaElement | null {
  return textareaWrap.value?.querySelector('textarea') ?? null;
}

/** 在光标处插入文本并恢复光标 */
function insertAtCursor(text: string) {
  const el = getTextarea();
  if (!el) {
    value.value = `${value.value}${text}`;
    return;
  }
  const source = value.value;
  const start = el.selectionStart ?? source.length;
  const end = el.selectionEnd ?? start;
  value.value = source.slice(0, start) + text + source.slice(end);
  requestAnimationFrame(() => {
    el.focus();
    el.setSelectionRange(start + text.length, start + text.length);
  });
}

/** 用前后缀包裹选区；无选区时插入占位文本并选中，便于直接改写 */
function applySnippet(prefix: string, suffix = '', placeholder = '') {
  const el = getTextarea();
  const source = value.value;
  if (!el) {
    value.value = `${source}${prefix}${placeholder}${suffix}`;
    return;
  }
  const start = el.selectionStart ?? source.length;
  const end = el.selectionEnd ?? start;
  const selected = source.slice(start, end) || placeholder;
  value.value =
    source.slice(0, start) + prefix + selected + suffix + source.slice(end);
  requestAnimationFrame(() => {
    el.focus();
    const from = start + prefix.length;
    el.setSelectionRange(from, from + selected.length);
  });
}

/** 行首类标记（标题 / 引用 / 列表）：保证从行首插入 */
function applyLinePrefix(prefix: string) {
  const el = getTextarea();
  const source = value.value;
  const caret = el?.selectionStart ?? source.length;
  const lineStart = source.lastIndexOf('\n', Math.max(0, caret - 1)) + 1;
  value.value = source.slice(0, lineStart) + prefix + source.slice(lineStart);
  requestAnimationFrame(() => {
    if (!el) return;
    el.focus();
    const next = caret + prefix.length;
    el.setSelectionRange(next, next);
  });
}

async function uploadImage(file: File) {
  if (!isSupportedImageFile(file)) {
    message.warning(IMAGE_UPLOAD_TYPE_HINT);
    return;
  }
  uploading.value = true;
  try {
    const formData = new FormData();
    formData.append('file', file);
    const res: any = await requestClient.post('/upload', formData, {
      headers: { 'Content-Type': 'multipart/form-data' },
    });
    const url = res?.url ?? res?.data?.url;
    if (!url) {
      message.error('上传失败：未获取到图片地址');
      return;
    }
    insertAtCursor(`![${file.name}](${url})`);
    message.success('图片已插入');
  } catch {
    message.error('图片上传失败');
  } finally {
    uploading.value = false;
  }
}

function onPaste(event: ClipboardEvent) {
  const items = event.clipboardData?.items;
  if (!items) return;
  for (const item of items) {
    if (isSupportedImageFile(item)) {
      event.preventDefault();
      const file = item.getAsFile();
      if (file) uploadImage(file);
      return;
    }
  }
}

function onDragOver(event: DragEvent) {
  if (event.dataTransfer?.types?.includes('Files')) {
    event.preventDefault();
    dragging.value = true;
  }
}

function onDragLeave() {
  dragging.value = false;
}

function onDrop(event: DragEvent) {
  dragging.value = false;
  const files = Array.from(event.dataTransfer?.files ?? []);
  const images = files.filter((file) => isSupportedImageFile(file));
  if (images.length === 0) return;
  event.preventDefault();
  for (const file of images) uploadImage(file);
}

/** n-upload 自定义上传：拿到原始 File 后走统一上传逻辑 */
function customRequest({ file }: { file: any }) {
  const raw = file?.file;
  if (raw instanceof File) uploadImage(raw);
}

const tools = [
  { hint: '标题', label: 'H', run: () => applyLinePrefix('## ') },
  { hint: '加粗', label: 'B', run: () => applySnippet('**', '**', '加粗文本') },
  { hint: '斜体', label: 'I', run: () => applySnippet('*', '*', '斜体文本') },
  { hint: '行内代码', label: '</>', run: () => applySnippet('`', '`', '代码') },
  {
    hint: '代码块',
    label: '{ }',
    run: () => applySnippet('\n```\n', '\n```\n', '// 代码'),
  },
  { hint: '引用', label: '❝', run: () => applyLinePrefix('> ') },
  { hint: '无序列表', label: '•', run: () => applyLinePrefix('- ') },
  { hint: '有序列表', label: '1.', run: () => applyLinePrefix('1. ') },
];
</script>

<template>
  <div class="mde" :class="{ 'mde--drag': dragging }">
    <div class="mde-toolbar">
      <div class="mde-tools">
        <NTooltip v-for="tool in tools" :key="tool.hint" trigger="hover">
          <template #trigger>
            <NButton size="tiny" quaternary class="mde-tool" @click="tool.run()">
              {{ tool.label }}
            </NButton>
          </template>
          {{ tool.hint }}
        </NTooltip>

        <NTooltip trigger="hover">
          <template #trigger>
            <NButton size="tiny" quaternary class="mde-tool" @click="applySnippet('[', '](https://)', '链接文本')">
              <template #icon>
                <NIcon :size="14"><LinkIcon /></NIcon>
              </template>
            </NButton>
          </template>
          链接
        </NTooltip>

        <NUpload
          :show-file-list="false"
          :custom-request="customRequest"
          :accept="SUPPORTED_IMAGE_ACCEPT"
        >
          <NTooltip trigger="hover">
            <template #trigger>
              <NButton size="tiny" quaternary class="mde-tool" :loading="uploading">
                <template #icon>
                  <NIcon :size="14"><ImageIcon /></NIcon>
                </template>
                图片
              </NButton>
            </template>
            上传图片并插入到光标处
          </NTooltip>
        </NUpload>
      </div>

      <NRadioGroup v-model:value="mode" size="small">
        <NRadioButton value="split">分栏</NRadioButton>
        <NRadioButton value="edit">编辑</NRadioButton>
        <NRadioButton value="preview">预览</NRadioButton>
      </NRadioGroup>
    </div>

    <div
      class="mde-body"
      :class="`mde-body--${mode}`"
      @dragover="onDragOver"
      @dragleave="onDragLeave"
      @drop="onDrop"
    >
      <div v-if="mode !== 'preview'" ref="textareaWrap" class="mde-pane">
        <NInput
          v-model:value="value"
          type="textarea"
          :autosize="{ minRows: rows, maxRows: rows + 4 }"
          :placeholder="placeholder"
          @paste="onPaste"
        />
      </div>

      <div v-if="mode !== 'edit'" class="mde-pane mde-pane--preview">
        <!-- eslint-disable-next-line vue/no-v-html -->
        <div v-if="html" class="md-body" v-html="html"></div>
        <div v-else class="mde-empty">右侧实时预览，暂未填写内容</div>
      </div>
    </div>

    <div class="mde-footer">
      <span>支持 Markdown 语法 · 可直接粘贴或拖入图片（PNG/JPG/GIF/WebP/BMP，≤10MB）</span>
      <span v-if="imageCount > 0">已插入 {{ imageCount }} 张图片</span>
    </div>
  </div>
</template>

<style scoped>
.mde {
  width: 100%;
  border: 1px solid hsl(220 14% 88%);
  border-radius: 10px;
  background: hsl(0 0% 100%);
  transition: border-color 0.2s;
}

.mde--drag {
  border-color: hsl(var(--codify-primary));
  box-shadow: 0 0 0 3px hsl(var(--codify-primary) / 0.12);
}

:global(.dark) .mde {
  border-color: hsl(220 14% 26%);
  background: transparent;
}

.mde-toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 6px 8px;
  border-bottom: 1px solid hsl(220 14% 92%);
}

:global(.dark) .mde-toolbar {
  border-bottom-color: hsl(220 14% 24%);
}

.mde-tools {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 2px;
}

.mde-tool {
  min-width: 28px;
  font-weight: 600;
}

.mde-body {
  display: grid;
  gap: 0;
}

.mde-body--split {
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
}

.mde-body--edit,
.mde-body--preview {
  grid-template-columns: minmax(0, 1fr);
}

@media (max-width: 860px) {
  .mde-body--split {
    grid-template-columns: minmax(0, 1fr);
  }
}

.mde-pane {
  min-width: 0;
  padding: 8px 10px;
}

.mde-body--split .mde-pane + .mde-pane {
  border-left: 1px solid hsl(220 14% 92%);
}

:global(.dark) .mde-body--split .mde-pane + .mde-pane {
  border-left-color: hsl(220 14% 24%);
}

.mde-pane--preview {
  max-height: 420px;
  min-height: 180px;
  overflow: auto;
}

.mde-empty {
  padding: 28px 0;
  color: hsl(220 9% 60%);
  font-size: 12px;
  text-align: center;
}

.mde-footer {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 6px 10px;
  border-top: 1px solid hsl(220 14% 92%);
  color: hsl(220 9% 55%);
  font-size: 12px;
}

:global(.dark) .mde-footer {
  border-top-color: hsl(220 14% 24%);
}
</style>
