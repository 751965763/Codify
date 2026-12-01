<script setup lang="ts">
/**
 * 只读分享页（Sprint 5，FR-06-10/11/12/13/16，FR-07-02，AC-05/06/10）：
 * 同屏 = 只读代码（Monaco）+ 页面复现 iframe（独立源沙箱）+ 错误面板（可跳转堆栈行）
 * + 批注线程 + 查看者水印。访问经四道闸（短码/未撤销/未过期/范围），审计留痕。
 */
defineOptions({ name: 'ShareView' });

import { computed, onMounted, ref } from 'vue';
import { useRoute } from 'vue-router';

import {
  NButton,
  NEmpty,
  NInput,
  NSelect,
  NSpin,
  NTag,
  useMessage,
} from 'naive-ui';

import { helpApi, type HelpApi } from '#/api/codify/help';
import { languageForFileName, monaco, setupMonaco, type Monaco } from '#/codify/editor/monaco';

const route = useRoute();
const message = useMessage();

const shortCode = computed(() => String(route.params.code ?? ''));
const loading = ref(true);
const errorMsg = ref('');
const needPassword = ref(false);
const password = ref('');

const ctx = ref<HelpApi.AccessVO | null>(null);
const activePath = ref('');
const errors = ref<HelpApi.ErrorItem[]>([]);
const comments = ref<HelpApi.CommentDTO[]>([]);
const commentText = ref('');
const commentLine = ref<null | number>(null);
const errorLevelFilter = ref<string>('ALL');
const errorKeyword = ref('');

const editorHost = ref<HTMLDivElement | null>(null);
let editor: Monaco.editor.IStandaloneCodeEditor | null = null;

const STATUS_META: Record<string, { label: string; type: 'default' | 'info' | 'success' | 'warning' }> = {
  LOCATED: { label: '已定位', type: 'info' },
  PENDING: { label: '待处理', type: 'warning' },
  RESOLVED: { label: '已解决', type: 'success' },
  CLOSED: { label: '已关闭', type: 'default' },
};

const fileOptions = computed(() =>
  (ctx.value?.files ?? []).map((f) => ({
    label: f.path,
    value: f.path,
  })),
);

const filteredErrors = computed(() =>
  errors.value.filter((e) => {
    const levelOk = errorLevelFilter.value === 'ALL' || e.level === errorLevelFilter.value;
    const kw = errorKeyword.value.trim().toLowerCase();
    const kwOk = !kw || e.message.toLowerCase().includes(kw);
    return levelOk && kwOk;
  }),
);

const isMasked = (path: string) =>
  ctx.value?.files.some((f) => f.path === path && f.masked) ?? false;

async function loadWithPassword() {
  loading.value = true;
  errorMsg.value = '';
  try {
    ctx.value = await helpApi.access(shortCode.value, needPassword.value ? password.value : undefined);
    setupMonaco();
    // 报错在求助单创建时冻结（FR-06-03），随 access 一起返回
    errors.value = ctx.value.errors ?? [];
    await openFirstFile();
    await loadComments();
    needPassword.value = false;
  } catch (error) {
    const msg = (error as Error)?.message ?? '';
    if (msg.includes('口令')) {
      needPassword.value = true;
    }
    errorMsg.value = msg || '无法打开分享链接';
  } finally {
    loading.value = false;
  }
}

async function openFirstFile() {
  const first = ctx.value?.files?.[0];
  if (first) {
    await openFile(first.path);
  }
}

async function openFile(path: string) {
  activePath.value = path;
  try {
    const file = await helpApi.shareFile(shortCode.value, path);
    if (!editor && editorHost.value) {
      editor = monaco.editor.create(editorHost.value, {
        automaticLayout: true,
        fontSize: 13,
        lineNumbers: 'on',
        readOnly: true,
        theme: 'vs',
      });
    }
    if (editor) {
      editor.setModel(
        monaco.editor.createModel(file.content, languageForFileName(path)),
      );
    }
  } catch {
    message.error(`读取文件失败：${path}`);
  }
}

/** AC-10：点击错误堆栈中的文件与行号，跳转到对应代码行。 */
async function jumpToError(e: HelpApi.ErrorItem) {
  if (!e.filePath) {
    message.info('该报错没有文件定位信息');
    return;
  }
  await openFile(e.filePath);
  if (editor && e.lineNo) {
    editor.revealLineInCenter(e.lineNo);
    editor.setPosition({ lineNumber: e.lineNo, column: 1 });
    editor.focus();
    message.info(`已定位到 ${e.filePath}:${e.lineNo}${isMasked(e.filePath) ? '（该文件含已打码内容）' : ''}`);
  }
}

async function loadComments() {
  try {
    comments.value = (await helpApi.shareComments(shortCode.value)) ?? [];
  } catch {
    comments.value = [];
  }
}

async function addComment() {
  if (!commentText.value.trim()) return;
  try {
    await helpApi.addComment(ctx.value!.helpRequestId, {
      content: commentText.value.trim(),
      filePath: activePath.value || null,
      lineNo: commentLine.value,
    });
    commentText.value = '';
    commentLine.value = null;
    await loadComments();
    message.success('批注已提交');
  } catch {
    // 拦截器统一提示
  }
}

async function changeStatus(status: string) {
  try {
    await helpApi.changeStatus(ctx.value!.helpRequestId, status);
    ctx.value!.status = status as never;
    message.success('状态已更新');
  } catch {
    // 拦截器统一提示
  }
}

onMounted(async () => {
  setupMonaco();
  await loadWithPassword();
});
</script>

<template>
  <div class="relative min-h-screen bg-gray-50 dark:bg-gray-900">
    <!-- 查看者水印（FR-06-16） -->
    <div
      v-if="ctx"
      class="pointer-events-none fixed inset-0 z-50 select-none overflow-hidden"
    >
      <div
        v-for="i in 12"
        :key="i"
        class="absolute rotate-[-24deg] text-lg text-gray-400/25"
        :style="{
          left: `${(i % 3) * 34 + 4}%`,
          top: `${Math.floor((i - 1) / 3) * 22 + 8}%`,
        }"
      >
        {{ ctx.viewerName }} · {{ new Date().toLocaleDateString() }}
      </div>
    </div>

    <div class="mx-auto max-w-[1400px] p-4">
      <NSpin :show="loading">
        <!-- 口令输入（FR-06-08 PASSWORD scope） -->
        <div v-if="needPassword" class="mx-auto mt-24 max-w-md rounded-lg border border-gray-200 bg-white p-6 dark:border-gray-700 dark:bg-gray-800">
          <div class="mb-3 text-base font-semibold">该链接需要访问口令</div>
          <NInput
            v-model:value="password"
            type="password"
            placeholder="请输入教师提供的口令"
            @keydown.enter="loadWithPassword"
          />
          <NButton class="mt-3 w-full" type="primary" @click="loadWithPassword">
            打开分享内容
          </NButton>
          <div v-if="errorMsg" class="mt-2 text-xs text-red-500">{{ errorMsg }}</div>
        </div>

        <NEmpty v-else-if="errorMsg && !ctx" :description="errorMsg" class="mt-24" />

        <template v-else-if="ctx">
          <!-- 问题描述 + 状态 + 标签（FR-07-02 同屏） -->
          <div class="mb-4 rounded-lg border border-gray-200 bg-white p-4 dark:border-gray-700 dark:bg-gray-800">
            <div class="mb-2 flex flex-wrap items-center gap-2">
              <span class="text-lg font-semibold">{{ ctx.title }}</span>
              <NTag size="small" :type="STATUS_META[ctx.status]?.type ?? 'default'" :bordered="false">
                {{ STATUS_META[ctx.status]?.label ?? ctx.status }}
              </NTag>
              <NTag
                v-for="tag in (ctx.errorTags ?? '').split(',').filter(Boolean)"
                :key="tag"
                size="small"
                type="error"
                :bordered="false"
              >
                {{ tag }}
              </NTag>
              <NTag v-if="ctx.maskedCount > 0" size="small" :bordered="false" type="warning">
                已脱敏 {{ ctx.maskedCount }} 个文件
              </NTag>
              <!-- 教师状态流转（FR-06-15） -->
              <template v-if="ctx.viewerIsTeacher">
                <NButton
                  v-for="s in ['LOCATED', 'RESOLVED', 'CLOSED'].filter((s) => s !== ctx?.status)"
                  :key="s"
                  size="tiny"
                  @click="changeStatus(s)"
                >
                  标记{{ STATUS_META[s]?.label }}
                </NButton>
              </template>
            </div>
            <div v-if="ctx.description" class="text-sm text-gray-600 dark:text-gray-300">
              {{ ctx.description }}
            </div>
            <div class="mt-1 text-xs text-gray-400">
              查看者：{{ ctx.viewerName }}（本次访问已记录审计日志）
            </div>
          </div>

          <div class="grid grid-cols-1 gap-4 lg:grid-cols-2">
            <!-- 只读代码（FR-06-10） -->
            <div class="rounded-lg border border-gray-200 bg-white dark:border-gray-700 dark:bg-gray-800">
              <div class="border-b border-gray-200 p-2 dark:border-gray-700">
                <NSelect
                  size="small"
                  :value="activePath"
                  :options="fileOptions"
                  placeholder="选择文件"
                  @update:value="openFile"
                />
              </div>
              <div ref="editorHost" class="h-[420px]" />
            </div>

            <!-- 页面复现（独立源沙箱，FR-06-11） -->
            <div class="rounded-lg border border-gray-200 bg-white dark:border-gray-700 dark:bg-gray-800">
              <div class="border-b border-gray-200 p-2 text-xs font-medium text-gray-500 dark:border-gray-700">
                页面复现（独立源沙箱，与提交时一致）
              </div>
              <iframe
                :src="ctx.reproduceUrl"
                sandbox="allow-scripts allow-forms allow-modals allow-popups"
                referrerpolicy="no-referrer"
                class="h-[420px] w-full bg-white"
                title="求助页面复现"
              />
            </div>

            <!-- 错误面板（FR-06-03/06-12：级别折叠、检索、堆栈跳转） -->
            <div class="rounded-lg border border-gray-200 bg-white p-3 dark:border-gray-700 dark:bg-gray-800">
              <div class="mb-2 flex items-center gap-2">
                <span class="text-sm font-medium">错误面板</span>
                <NSelect
                  v-model:value="errorLevelFilter"
                  size="tiny"
                  class="!w-24"
                  :options="[
                    { label: '全部级别', value: 'ALL' },
                    { label: 'error', value: 'error' },
                    { label: 'warn', value: 'warn' },
                  ]"
                />
                <NInput
                  v-model:value="errorKeyword"
                  size="small"
                  placeholder="关键字检索"
                  clearable
                />
              </div>
              <div class="max-h-[380px] overflow-auto font-mono text-xs">
                <div
                  v-for="(e, i) in filteredErrors"
                  :key="i"
                  class="mb-1 cursor-pointer rounded p-1 hover:bg-gray-100 dark:hover:bg-gray-700"
                  @click="jumpToError(e)"
                >
                  <NTag size="tiny" :bordered="false" :type="e.level === 'error' ? 'error' : 'warning'">
                    {{ e.type }}
                  </NTag>
                  {{ e.message?.slice(0, 110) }}
                  <span v-if="e.filePath" class="text-blue-500">
                    {{ e.filePath }}:{{ e.lineNo }} ↗
                  </span>
                </div>
                <div v-if="filteredErrors.length === 0" class="py-6 text-center text-gray-400">
                  暂无报错记录（30 分钟内）
                </div>
              </div>
            </div>

            <!-- 批注线程（FR-06-13） -->
            <div class="rounded-lg border border-gray-200 bg-white p-3 dark:border-gray-700 dark:bg-gray-800">
              <div class="mb-2 text-sm font-medium">批注（{{ comments.length }}）</div>
              <div class="mb-3 max-h-[300px] overflow-auto">
                <div
                  v-for="c in comments"
                  :key="c.id"
                  class="mb-2 rounded border border-gray-100 p-2 text-xs dark:border-gray-700"
                >
                  <div class="mb-1 text-gray-400">
                    <span v-if="c.filePath" class="font-mono text-blue-500">
                      {{ c.filePath }}{{ c.lineNo ? `:${c.lineNo}` : '' }}
                    </span>
                    · {{ c.createdAt?.replace('T', ' ').slice(0, 19) }}
                  </div>
                  <div>{{ c.content }}</div>
                </div>
                <div v-if="comments.length === 0" class="text-xs text-gray-400">
                  暂无批注
                </div>
              </div>
              <NInput
                v-model:value="commentText"
                type="textarea"
                :rows="2"
                :placeholder="`添加批注${activePath ? `（当前文件 ${activePath}${commentLine ? ` 第${commentLine}行` : ''}）` : ''}`"
              />
              <div class="mt-2 flex justify-end">
                <NButton size="small" type="primary" @click="addComment">提交批注</NButton>
              </div>
            </div>
          </div>
        </template>
      </NSpin>
    </div>
  </div>
</template>
