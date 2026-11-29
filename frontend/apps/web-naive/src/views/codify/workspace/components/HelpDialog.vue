<script setup lang="ts">
/**
 * 一键求助对话框（Sprint 5，FR-06-01/05/06，AC-05/07）：
 * 采集脱敏预览（masked/excluded 标记逐项确认）→ 提交 → 展示分享短链（可复制）。
 */
import { computed, ref, watch } from 'vue';

import {
  NAlert,
  NButton,
  NCollapse,
  NCollapseItem,
  NInput,
  NModal,
  NSpin,
  NTag,
  useMessage,
} from 'naive-ui';

import { helpApi, type HelpApi } from '#/api/codify/help';

const props = defineProps<{ show: boolean; workspaceId: number }>();
const emit = defineEmits<{ (e: 'update:show', v: boolean): void }>();

const message = useMessage();
const loading = ref(false);
const submitting = ref(false);
const preview = ref<HelpApi.CollectPreview | null>(null);
const title = ref('');
const description = ref('');
const confirmed = ref(false);
const result = ref<{ shareUrl: string; shortCode: string } | null>(null);
const errorMsg = ref('');

/** 环境上下文（FR-06-05） */
const contextJson = computed(() =>
  JSON.stringify({
    collectedAt: new Date().toISOString(),
    userAgent: navigator.userAgent,
    viewport: `${window.innerWidth}x${window.innerHeight}`,
    url: location.href,
  }),
);

async function loadPreview() {
  loading.value = true;
  result.value = null;
  errorMsg.value = '';
  confirmed.value = false;
  try {
    preview.value = await helpApi.collect(props.workspaceId);
  } finally {
    loading.value = false;
  }
}

/** 页面渲染快照（FR-06-04）：尝试截取预览 iframe 的 DOM 摘要 + 视口。 */
function buildPageCapture(): { domDigest: string; viewport: string } {
  const iframe = document.querySelector<HTMLIFrameElement>('iframe[title="工作区预览"]');
  let digest = '';
  try {
    if (iframe?.contentDocument?.body) {
      // DOM 摘要：层级结构摘要（前 4000 字符，避免过大）
      digest = summarize(iframe.contentDocument.body, 0).slice(0, 4000);
    }
  } catch {
    digest = '';
  }
  return {
    domDigest: digest || '(无法读取 iframe 内容：跨源沙箱，已记录视口与时间戳)',
    viewport: `${window.innerWidth}x${window.innerHeight}`,
  };
}

function summarize(el: Element, depth: number): string {
  if (depth > 4) return '';
  let out = `${'  '.repeat(depth)}<${el.tagName.toLowerCase()}`;
  if (el.id) out += ` #${el.id}`;
  if (el.className && typeof el.className === 'string') out += ` .${el.className.split(' ').filter(Boolean).join('.')}`;
  out += '>\n';
  for (const child of Array.from(el.children).slice(0, 20)) {
    out += summarize(child, depth + 1);
  }
  return out;
}

async function submit() {
  if (!title.value.trim()) {
    message.error('请填写问题标题');
    return;
  }
  if (!confirmed.value) {
    message.error('请先勾选确认脱敏检查结果');
    return;
  }
  submitting.value = true;
  errorMsg.value = '';
  try {
    const capture = buildPageCapture();
    const maskedPaths = (preview.value?.files ?? [])
      .filter((f) => f.maskFlag === 'MASKED')
      .map((f) => f.path);
    const excludedPaths = (preview.value?.files ?? [])
      .filter((f) => f.maskFlag === 'EXCLUDED' || f.maskFlag === 'TOO_LARGE')
      .map((f) => f.path);
    const resultData = await helpApi.create({
      contextJson: contextJson.value,
      description: description.value,
      domDigest: capture.domDigest,
      excludedPaths,
      maskedPaths,
      title: title.value.trim(),
      viewport: capture.viewport,
      workspaceId: props.workspaceId,
    });
    result.value = {
      shareUrl: resultData.shareUrl,
      shortCode: resultData.shareLink.shortCode,
    };
    message.success('求助已提交，分享链接已生成');
  } catch (error) {
    errorMsg.value = (error as Error)?.message ?? '提交失败';
  } finally {
    submitting.value = false;
  }
}

async function copyLink() {
  if (!result.value) return;
  await navigator.clipboard.writeText(result.value.shareUrl);
  message.success('链接已复制，发给老师吧');
}

watch(
  () => props.show,
  (v) => {
    if (v) {
      title.value = '';
      description.value = '';
      loadPreview();
    }
  },
);
</script>

<template>
  <NModal
    :show="show"
    preset="card"
    title="一键求助"
    style="width: 640px"
    @update:show="emit('update:show', $event)"
  >
    <NSpin :show="loading">
      <!-- 提交成功：分享链接（AC-05） -->
      <NAlert v-if="result" type="success" title="求助已提交">
        <div class="mb-2 text-sm">把下面的链接发给老师，打开即可看到代码、页面复现与报错：</div>
        <div class="flex items-center gap-2">
          <NInput :value="result.shareUrl" readonly />
          <NButton type="primary" @click="copyLink">复制链接</NButton>
        </div>
        <div class="mt-2 text-xs text-gray-400">
          短码 {{ result.shortCode }} · 默认 7 天有效、本课程教师可见 · 可在求助工单中撤销
        </div>
      </NAlert>

      <template v-else>
        <div class="mb-2">
          <div class="mb-1 text-xs font-medium text-gray-500">问题标题 *</div>
          <NInput v-model:value="title" placeholder="如：点击按钮页面报错 Uncaught TypeError" />
        </div>
        <div class="mb-3">
          <div class="mb-1 text-xs font-medium text-gray-500">问题描述</div>
          <NInput
            v-model:value="description"
            type="textarea"
            :rows="3"
            placeholder="做了什么操作？期望什么结果？实际看到什么？"
          />
        </div>

        <!-- 脱敏二次确认（FR-06-06 / AC-07） -->
        <NAlert
          v-if="preview && (preview.maskedCount > 0 || preview.excludedCount > 0)"
          type="warning"
          class="mb-2"
          title="脱敏检查：以下文件将被打码或排除"
        >
          <div class="text-xs">
            打码 {{ preview.maskedCount }} 个（凭据值替换为 [REDACTED]，键名保留）·
            排除 {{ preview.excludedCount }} 个（.env/密钥/凭据类文件，不进入分享内容）
          </div>
        </NAlert>
        <NCollapse v-if="preview" class="mb-3">
          <NCollapseItem
            :title="`工作区文件清单（${preview.files.length} 个）`"
            name="files"
          >
            <div class="max-h-40 overflow-auto">
              <div
                v-for="f in preview.files"
                :key="f.path"
                class="flex items-center justify-between px-1 py-0.5 text-xs"
              >
                <span class="truncate font-mono" :title="f.path">{{ f.path }}</span>
                <NTag
                  size="tiny"
                  :bordered="false"
                  :type="f.maskFlag === 'OK' ? 'default' : f.maskFlag === 'MASKED' ? 'warning' : 'error'"
                >
                  {{ f.maskFlag === 'OK' ? '原样分享'
                    : f.maskFlag === 'MASKED' ? '已打码'
                    : f.maskFlag === 'EXCLUDED' ? '已排除' : '过大跳过' }}
                </NTag>
              </div>
            </div>
          </NCollapseItem>
          <NCollapseItem
            :title="`浏览器报错（${preview.errors.length} 条，最近 30 分钟）`"
            name="errors"
          >
            <div class="max-h-40 overflow-auto font-mono text-xs">
              <div v-if="preview.errors.length === 0" class="text-gray-400">
                暂无采集到的报错（报错会在预览页运行时自动采集）
              </div>
              <div v-for="(e, i) in preview.errors" :key="i" class="mb-1">
                <NTag size="tiny" :bordered="false" type="error">{{ e.level }}</NTag>
                {{ e.message?.slice(0, 80) }}
                <span v-if="e.filePath" class="text-gray-400">
                  @ {{ e.filePath }}:{{ e.lineNo }}
                </span>
              </div>
            </div>
          </NCollapseItem>
        </NCollapse>

        <label class="mb-3 flex cursor-pointer items-center gap-2 text-sm">
          <input v-model="confirmed" type="checkbox" />
          我已确认以上脱敏与排除结果，同意打包分享
        </label>

        <NAlert v-if="errorMsg" type="error" class="mb-2">{{ errorMsg }}</NAlert>
      </template>
    </NSpin>

    <template #footer>
      <div class="flex justify-between">
        <NButton quaternary @click="emit('update:show', false)">
          {{ result ? '关闭' : '取消' }}
        </NButton>
        <NButton
          v-if="!result"
          type="primary"
          :loading="submitting"
          :disabled="!preview"
          @click="submit"
        >
          确认并生成分享链接
        </NButton>
      </div>
    </template>
  </NModal>
</template>
