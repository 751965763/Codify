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
  NSelect,
  NSpin,
  NTag,
  useMessage,
} from 'naive-ui';

import {
  assignmentApi,
  type AssignmentApi,
} from '#/api/codify/assignment';

const props = defineProps<{ courseId: number; show: boolean }>();
const emit = defineEmits<{ (e: 'update:show', v: boolean): void }>();

const message = useMessage();
const loading = ref(false);
const submitting = ref(false);
const assignments = ref<AssignmentApi.AssignmentWithCount[]>([]);
const selectedId = ref<number | null>(null);
const lateReason = ref('');
const result = ref<AssignmentApi.SubmitResult | null>(null);
const errorMsg = ref('');

const selected = computed(() =>
  assignments.value.find((a) => a.id === selectedId.value) ?? null,
);

/** 截止状态：ON_TIME / LATE_ALLOWED / CLOSED（与后端 AssignmentService 一致） */
const deadlineState = computed(() => {
  const a = selected.value;
  if (!a?.deadline) return 'ON_TIME';
  if (dayjs().isBefore(dayjs(a.deadline))) return 'ON_TIME';
  return a.allowLate === 1 ? 'LATE_ALLOWED' : 'CLOSED';
});

const attemptsLeft = computed(() => {
  const a = selected.value;
  return a ? a.maxAttempts - a.attemptCount : 0;
});

const selectOptions = computed(() =>
  assignments.value.map((a) => ({
    label: `${a.title}（已交 ${a.attemptCount}/${a.maxAttempts}）`,
    value: a.id,
    disabled: a.attemptCount >= a.maxAttempts,
  })),
);

async function load() {
  loading.value = true;
  result.value = null;
  errorMsg.value = '';
  try {
    assignments.value = (await assignmentApi.listByCourse(props.courseId)) ?? [];
    // 默认选中第一个还有提交次数的作业
    const first = assignments.value.find((a) => a.attemptCount < a.maxAttempts);
    selectedId.value = first?.id ?? null;
  } finally {
    loading.value = false;
  }
}

async function submit() {
  if (!selectedId.value) return;
  submitting.value = true;
  errorMsg.value = '';
  try {
    result.value = await assignmentApi.submit(
      selectedId.value,
      deadlineState.value === 'LATE_ALLOWED'
        ? lateReason.value.trim() || '迟交'
        : undefined,
    );
    message.success(result.value?.message || '提交成功');
  } catch (error) {
    // FR-05-07：异常给出明确错误原因 + 重试入口（对话框保持打开）
    errorMsg.value = (error as Error)?.message ?? '提交失败，请稍后重试';
  } finally {
    submitting.value = false;
  }
}

watch(
  () => props.show,
  (v) => {
    if (v) load();
  },
);
</script>

<template>
  <NModal
    :show="show"
    preset="card"
    title="提交作业"
    style="width: 560px"
    @update:show="emit('update:show', $event)"
  >
    <NSpin :show="loading">
      <NEmpty
        v-if="assignments.length === 0 && !loading"
        description="本课程暂未发布作业"
      />
      <template v-if="selected">
        <NSelect
          v-model:value="selectedId"
          class="mb-3"
          :options="selectOptions"
          placeholder="选择要提交的作业"
        />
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
          </div>
          <div class="text-xs text-gray-500">
            截止时间：{{ selected.deadline ? dayjs(selected.deadline).format('YYYY-MM-DD HH:mm') : '不限' }}
            · 剩余提交次数：{{ attemptsLeft }}/{{ selected.maxAttempts }}
          </div>
          <div v-if="selected.description" class="mt-2 text-xs text-gray-500">
            {{ selected.description }}
          </div>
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

        <!-- 提交结果（FR-05-03 提交单核心字段 + FR-05-07 反馈） -->
        <NAlert v-if="result" type="success" class="mb-3" title="提交成功">
          第 {{ result.attemptNo }} 次提交 · commit
          <span class="font-mono">{{ result.gitCommit?.slice(0, 10) }}</span>
          <NTag v-if="result.status === 'LATE'" size="small" type="warning" class="ml-2">
            迟交
          </NTag>
          <div class="mt-1 text-xs text-gray-500">
            教师可在批改界面还原该版本的页面与代码。可在截止次数内继续修改后再次提交。
          </div>
        </NAlert>
        <NAlert v-if="errorMsg" type="error" class="mb-3" title="提交失败">
          {{ errorMsg }}
        </NAlert>
      </template>

      <NEmpty v-if="assignments.length > 0 && !selected && !loading" description="所有作业均已达到提交次数上限" />
    </NSpin>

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
