<script setup lang="ts">
/**
 * 提交作业对话框（Sprint 4，FR-05-02/04/07）：
 * 选择作业 → 截止/迟交/次数校验 → 提交 → 展示 commit 号与提交序号（重试入口）。
 */
import { computed, ref, watch } from 'vue';

import dayjs from 'dayjs';
import {
  NAlert,
  NButton,
  NEmpty,
  NInput,
  NModal,
  NSpin,
  NTag,
  useMessage,
} from 'naive-ui';

import {
  assignmentApi,
  type AssignmentApi,
} from '#/api/codify/assignment';
import {
  ATTACHMENT_ACCEPT,
  ATTACHMENT_MAX_COUNT,
  ATTACHMENT_MAX_SIZE,
  attachmentApi,
  type AttachmentApi,
  formatAttachmentSize,
} from '#/api/codify/attachment';
import AttachmentPreview from '#/views/codify/components/AttachmentPreview.vue';
import MarkdownView from '#/views/codify/components/MarkdownView.vue';

const props = defineProps<{ courseId: number; show: boolean }>();
const emit = defineEmits<{ (e: 'update:show', v: boolean): void }>();

const message = useMessage();
const loading = ref(false);
const submitting = ref(false);
const assignments = ref<AssignmentApi.AssignmentWithCount[]>([]);
const selectedId = ref<number | null>(null);
const lateReason = ref('');
const result = ref<AssignmentApi.SubmitResult | null>(null);
const mySubmissions = ref<AssignmentApi.SubmissionRow[]>([]);
const mySubmissionsLoading = ref(false);
const retryingSyncId = ref<number | null>(null);
const errorMsg = ref('');

// ===== 附件（V1.3）：提交前上传成临时态，提交时随 attachmentIds 绑定 =====
const pendingAttachments = ref<AttachmentApi.Attachment[]>([]);
const uploadingAttachment = ref(false);
const fileInput = ref<HTMLInputElement | null>(null);
const previewVisible = ref(false);
const previewItems = ref<AttachmentApi.Attachment[]>([]);
const previewTitle = ref('附件预览');

const selected = computed(() =>
  assignments.value.find((a) => a.id === selectedId.value) ?? null,
);

/** 截止状态：ON_TIME / LATE_ALLOWED / CLOSED（与后端 AssignmentService 一致） */
type DeadlineState = 'CLOSED' | 'LATE_ALLOWED' | 'ON_TIME';

function deadlineStateOf(
  a: AssignmentApi.AssignmentWithCount | null | undefined,
): DeadlineState {
  if (!a?.deadline) return 'ON_TIME';
  if (dayjs().isBefore(dayjs(a.deadline))) return 'ON_TIME';
  return a.allowLate === 1 ? 'LATE_ALLOWED' : 'CLOSED';
}

const deadlineState = computed(() => deadlineStateOf(selected.value));

/** 左栏列表项的状态文案与标签色 */
function deadlineMeta(state: DeadlineState) {
  if (state === 'ON_TIME') return { label: '进行中', type: 'success' as const };
  if (state === 'LATE_ALLOWED')
    return { label: '允许迟交', type: 'warning' as const };
  return { label: '已截止', type: 'error' as const };
}

const attemptsLeft = computed(() => {
  const a = selected.value;
  return a ? a.maxAttempts - a.attemptCount : 0;
});

async function load() {
  loading.value = true;
  result.value = null;
  errorMsg.value = '';
  pendingAttachments.value = [];
  try {
    assignments.value = (await assignmentApi.listByCourse(props.courseId)) ?? [];
    // 默认选中第一个作业；达到次数上限仍可查看同步失败记录并重试
    selectedId.value = assignments.value[0]?.id ?? null;
  } finally {
    loading.value = false;
  }
}

function triggerPick() {
  if (pendingAttachments.value.length >= ATTACHMENT_MAX_COUNT) {
    message.warning(`一次提交最多附 ${ATTACHMENT_MAX_COUNT} 个文件`);
    return;
  }
  fileInput.value?.click();
}

async function onFilesPicked(event: Event) {
  const input = event.target as HTMLInputElement;
  const picked = Array.from(input.files ?? []);
  input.value = '';
  const assignmentId = selectedId.value;
  if (!assignmentId || picked.length === 0) return;

  uploadingAttachment.value = true;
  try {
    for (const file of picked) {
      if (pendingAttachments.value.length >= ATTACHMENT_MAX_COUNT) {
        message.warning(`一次提交最多附 ${ATTACHMENT_MAX_COUNT} 个文件`);
        break;
      }
      if (file.size > ATTACHMENT_MAX_SIZE) {
        message.warning(`${file.name} 超过 10MB，请压缩后再选`);
        continue;
      }
      const uploaded = await attachmentApi.upload(assignmentId, file);
      if (uploaded) pendingAttachments.value.push(uploaded);
    }
  } catch {
    // 拦截器统一提示（类型/内容/份数不合法等）
  } finally {
    uploadingAttachment.value = false;
  }
}

async function removePending(item: AttachmentApi.Attachment) {
  try {
    await attachmentApi.remove(item.id);
    pendingAttachments.value = pendingAttachments.value.filter(
      (row) => row.id !== item.id,
    );
  } catch {
    // 拦截器统一提示
  }
}

/** 换作业或关闭对话框时丢弃未绑定的临时附件，避免留下孤儿文件 */
async function discardPending() {
  const leftovers = pendingAttachments.value;
  pendingAttachments.value = [];
  await Promise.all(
    leftovers.map((item) => attachmentApi.remove(item.id).catch(() => {})),
  );
}

async function openAttachments(row: AssignmentApi.SubmissionRow) {
  previewTitle.value = `第 ${row.attemptNo} 次提交 · 附件`;
  previewItems.value = (await attachmentApi.listBySubmission(row.id)) ?? [];
  previewVisible.value = true;
}

async function loadMySubmissions(assignmentId: number) {
  mySubmissionsLoading.value = true;
  try {
    mySubmissions.value = (await assignmentApi.listMySubmissions(assignmentId)) ?? [];
  } finally {
    mySubmissionsLoading.value = false;
  }
}

async function retrySync(row: AssignmentApi.SubmissionRow) {
  retryingSyncId.value = row.id;
  try {
    const updated = await assignmentApi.retrySync(row.id);
    if (updated.syncStatus === 'SYNCED') message.success('同步重试成功');
    else message.error('同步重试失败，请查看原因');
    await loadMySubmissions(row.assignmentId);
  } catch {
    // 拦截器统一提示
  } finally {
    retryingSyncId.value = null;
  }
}

async function submit() {
  const assignmentId = selectedId.value;
  if (!assignmentId) return;
  submitting.value = true;
  errorMsg.value = '';
  try {
    result.value = await assignmentApi.submit(
      assignmentId,
      deadlineState.value === 'LATE_ALLOWED'
        ? lateReason.value.trim() || '迟交'
        : undefined,
      pendingAttachments.value.map((item) => item.id),
    );
    // 已随提交绑定并冻结，清空本地待提交列表
    pendingAttachments.value = [];
    message.success(result.value?.message || '提交成功');
    await loadMySubmissions(assignmentId).catch(() => {});
  } catch (error) {
    // FR-05-07：异常给出明确错误原因 + 重试入口（对话框保持打开）
    errorMsg.value = (error as Error)?.message ?? '提交失败，请稍后重试';
  } finally {
    submitting.value = false;
  }
}

watch(selectedId, (assignmentId) => {
  // 换作业时已上传的临时附件不再适用，直接丢弃
  if (pendingAttachments.value.length > 0) void discardPending();
  if (assignmentId) void loadMySubmissions(assignmentId).catch(() => {});
});

watch(
  () => props.show,
  (v) => {
    if (v) {
      void load().then(() => {
        if (selectedId.value) {
          void loadMySubmissions(selectedId.value).catch(() => {});
        }
      });
    } else {
      // 关闭时清掉未随提交绑定的临时附件
      void discardPending();
    }
  },
);
</script>

<template>
  <NModal
    :show="show"
    preset="card"
    title="提交作业"
    style="width: min(980px, 96vw)"
    @update:show="emit('update:show', $event)"
  >
    <NSpin :show="loading">
      <NEmpty
        v-if="assignments.length === 0 && !loading"
        description="本课程暂未发布作业"
      />
      <div
        v-if="assignments.length > 0"
        class="grid grid-cols-1 md:h-[min(72vh,680px)] md:grid-cols-[270px_minmax(0,1fr)]"
      >
        <!-- 左栏：作业列表（替代原顶部下拉） -->
        <aside
          class="mb-3 max-h-52 overflow-y-auto pr-1 md:mb-0 md:max-h-none md:border-r md:border-gray-200 md:pr-3 md:dark:border-gray-700"
        >
          <div class="mb-2 px-1 text-xs font-medium text-gray-400">
            作业列表 · {{ assignments.length }}
          </div>
          <button
            v-for="a in assignments"
            :key="a.id"
            type="button"
            class="mb-2 block w-full rounded-lg border px-3 py-2 text-left transition-colors last:mb-0"
            :class="
              a.id === selectedId
                ? 'border-primary-400 bg-primary-50 dark:bg-primary-500/10'
                : 'border-gray-200 hover:border-primary-300 hover:bg-gray-50 dark:border-gray-700 dark:hover:bg-gray-800/60'
            "
            @click="selectedId = a.id"
          >
            <div
              class="line-clamp-2 text-sm font-medium"
              :class="a.id === selectedId ? 'text-primary-700 dark:text-primary-300' : ''"
            >
              {{ a.title }}
            </div>
            <div class="mt-1.5 flex flex-wrap items-center gap-x-2 gap-y-1 text-xs text-gray-500">
              <NTag
                size="tiny"
                :bordered="false"
                :type="deadlineMeta(deadlineStateOf(a)).type"
              >
                {{ deadlineMeta(deadlineStateOf(a)).label }}
              </NTag>
              <span>已交 {{ a.attemptCount }}/{{ a.maxAttempts }}</span>
              <span v-if="a.deadline" class="text-gray-400">
                截止 {{ dayjs(a.deadline).format('MM-DD HH:mm') }}
              </span>
            </div>
          </button>
        </aside>

        <!-- 右栏：作业内容 / 提交记录 / 附件 -->
        <section class="min-w-0 md:overflow-y-auto md:pl-4 md:pr-1">
      <template v-if="selected">
        <div class="mb-3 rounded border border-gray-200 p-3 text-sm dark:border-gray-700">
          <div class="mb-1 flex items-center gap-2">
            <span class="font-medium">{{ selected.title }}</span>
            <NTag
              size="small"
              :bordered="false"
              :type="deadlineState === 'ON_TIME' ? 'success' : deadlineState === 'LATE_ALLOWED' ? 'warning' : 'error'"
            >
              {{ deadlineState === 'ON_TIME'
                ? '进行中'
                : deadlineState === 'LATE_ALLOWED'
                  ? '已截止·允许迟交'
                  : '已截止' }}
            </NTag>
            <!-- G2：按小组发布时提示学生命中哪个小组（评分时小组同分） -->
            <NTag v-if="selected.groupAssignment" size="small" :bordered="false" type="info">
              {{ selected.groupName ? `小组作业 · ${selected.groupName}` : '小组作业' }}
            </NTag>
          </div>
          <div class="text-xs text-gray-500">
            截止时间：{{ selected.deadline ? dayjs(selected.deadline).format('YYYY-MM-DD HH:mm') : '不限' }}
            · 剩余提交次数：{{ attemptsLeft }}/{{ selected.maxAttempts }}
          </div>
          <div v-if="selected.description" class="mt-2">
            <MarkdownView :content="selected.description" />
          </div>
        </div>

        <div class="mb-3 rounded border border-gray-200 p-3 text-sm dark:border-gray-700">
          <div class="mb-2 font-medium">我的提交与同步状态</div>
          <NSpin :show="mySubmissionsLoading">
            <div v-if="mySubmissions.length === 0" class="text-xs text-gray-400">
              暂无提交记录
            </div>
            <div v-for="row in mySubmissions" :key="row.id" class="mb-2 last:mb-0">
              <div class="flex flex-wrap items-center gap-2">
                <span>第 {{ row.attemptNo }} 次</span>
                <NTag
                  size="small"
                  :bordered="false"
                  :type="row.syncStatus === 'FAILED' ? 'error' : row.syncStatus === 'SYNCED' ? 'success' : 'warning'"
                >
                  {{ row.syncStatus === 'FAILED' ? '同步失败' : row.syncStatus === 'SYNCED' ? '已同步' : '待同步' }}
                </NTag>
                <span class="font-mono text-xs text-gray-400">{{ row.gitCommit?.slice(0, 8) }}</span>
                <NButton size="tiny" text type="primary" @click="openAttachments(row)">
                  附件
                </NButton>
                <NButton
                  v-if="row.syncStatus === 'FAILED'"
                  size="tiny"
                  type="warning"
                  :loading="retryingSyncId === row.id"
                  @click="retrySync(row)"
                >
                  重试同步
                </NButton>
              </div>
              <div v-if="row.syncFailReason" class="mt-1 text-xs text-red-500">
                {{ row.syncFailReason }}
              </div>
            </div>
          </NSpin>
        </div>

        <NAlert
          v-if="deadlineState === 'LATE_ALLOWED'"
          type="warning"
          class="mb-3"
          title="本次提交将标记为迟交"
        >
          请填写迟交原因（教师可见）：
          <NInput
            v-model:value="lateReason"
            class="mt-2"
            placeholder="如：实验课请假"
          />
        </NAlert>

        <!-- 附件（V1.3，可选）：仍以代码提交为主，附件是说明文档 -->
        <div class="mb-3 rounded border border-gray-200 p-3 text-sm dark:border-gray-700">
          <div class="mb-1 flex items-center justify-between">
            <span class="font-medium">附件（可选）</span>
            <NButton
              size="tiny"
              :loading="uploadingAttachment"
              :disabled="pendingAttachments.length >= ATTACHMENT_MAX_COUNT"
              @click="triggerPick"
            >
              添加文件
            </NButton>
          </div>
          <div class="text-xs text-gray-500">
            支持 docx / pdf / 图片 / md / txt（旧版 doc、ppt、xls 可上传但不预览）；
            单个不超过 10MB，最多 {{ ATTACHMENT_MAX_COUNT }} 个。
          </div>
          <div v-if="pendingAttachments.length > 0" class="mt-2">
            <div
              v-for="item in pendingAttachments"
              :key="item.id"
              class="mb-1 flex items-center gap-2 last:mb-0"
            >
              <NTag size="small" :bordered="false">{{ item.extension.toUpperCase() }}</NTag>
              <span class="min-w-0 flex-1 truncate" :title="item.fileName">
                {{ item.fileName }}
              </span>
              <span class="text-xs text-gray-400">{{ formatAttachmentSize(item.sizeBytes) }}</span>
              <NButton size="tiny" text type="error" @click="removePending(item)">
                移除
              </NButton>
            </div>
            <div class="mt-1 text-xs text-gray-400">
              这些文件会在点击“提交当前工作区”时一并绑定，提交后不可修改。
            </div>
          </div>
          <input
            ref="fileInput"
            type="file"
            multiple
            class="hidden"
            :accept="ATTACHMENT_ACCEPT"
            @change="onFilesPicked"
          />
        </div>

        <!-- 提交结果（FR-05-03 提交单核心字段 + FR-05-07 反馈） -->
        <NAlert v-if="result" type="success" class="mb-3" title="提交已保存">
          第 {{ result.attemptNo }} 次提交 · commit
          <span class="font-mono">{{ result.gitCommit?.slice(0, 10) }}</span>
          <NTag size="small" type="warning" class="ml-2">代码同步中</NTag>
          <div class="mt-1 text-xs text-gray-500">
            提交版本已冻结，不受后续编辑影响。同步失败后可在上方按原版本重试。
          </div>
        </NAlert>
        <NAlert v-if="errorMsg" type="error" class="mb-3" title="提交失败">
          {{ errorMsg }}
        </NAlert>
      </template>

          <NEmpty
            v-else-if="!loading"
            description="请选择作业查看提交记录"
            class="py-10"
          />
        </section>
      </div>
    </NSpin>

    <AttachmentPreview
      v-model:show="previewVisible"
      :items="previewItems"
      :title="previewTitle"
    />

    <template #footer>
      <div class="flex justify-between">
        <NButton quaternary @click="emit('update:show', false)">关闭</NButton>
        <NButton
          type="primary"
          :disabled="!selected || attemptsLeft <= 0 || deadlineState === 'CLOSED'"
          :loading="submitting"
          @click="submit"
        >
          提交当前工作区
        </NButton>
      </div>
    </template>
  </NModal>
</template>
