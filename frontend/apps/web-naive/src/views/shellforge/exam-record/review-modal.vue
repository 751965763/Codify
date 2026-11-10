<script setup lang="ts">
defineOptions({ name: 'ExamRecordReviewModal' });
import { computed, ref, watch } from 'vue';
import { useMessage } from 'naive-ui';
import {
  adjustExamRecordScore,
  getExamRecordDetail,
  getExamRecordTranscript,
  type ExamRecordDTO,
} from '#/api/shellforge/exam-record';

const props = defineProps<{
  visible: boolean;
  record: ExamRecordDTO | null;
}>();

const emit = defineEmits<{
  (e: 'update:visible', value: boolean): void;
  (e: 'success'): void;
}>();

const message = useMessage();

// ===================== 数据加载 =====================
const loading = ref(false);
const detail = ref<ExamRecordDTO | null>(null);
const transcript = ref('');

watch(
  () => props.visible,
  (visible) => {
    if (!visible || !props.record) return;
    reviewScore.value = props.record.manualScore ?? props.record.score ?? null;
    reviewComment.value = props.record.adjustComment ?? '';
    fetchData();
  },
);

async function fetchData() {
  if (!props.record) return;
  loading.value = true;
  detail.value = null;
  transcript.value = '';
  try {
    const [d, t] = await Promise.all([
      getExamRecordDetail(props.record.id),
      getExamRecordTranscript(props.record.id),
    ]);
    detail.value = d ?? null;
    transcript.value = t?.transcript ?? '';
  } catch {
    // 拦截器统一提示，内容区显示空态
  } finally {
    loading.value = false;
  }
}

// ===================== 展示数据 =====================
const screenshots = computed(() =>
  (detail.value?.submitScreenshot ?? '').split(',').filter(Boolean),
);

const STATUS_TYPE_MAP: Record<string, 'success' | 'info' | 'warning' | 'default'> = {
  GRADED: 'success',
  SUBMITTED: 'info',
  IN_PROGRESS: 'warning',
};

const STATUS_LABEL_MAP: Record<string, string> = {
  GRADED: '已评分',
  SUBMITTED: '已提交',
  IN_PROGRESS: '进行中',
};

function statusType(status?: string) {
  return STATUS_TYPE_MAP[status ?? ''] ?? 'default';
}

function statusLabel(status?: string) {
  return STATUS_LABEL_MAP[status ?? ''] ?? status ?? '—';
}

// ===================== 批阅提交 =====================
const reviewScore = ref<number | null>(null);
const reviewComment = ref('');
const submitting = ref(false);

function close() {
  emit('update:visible', false);
}

async function handleSubmit() {
  if (!props.record) return;
  if (reviewScore.value == null) {
    message.warning('请输入分数');
    return;
  }
  submitting.value = true;
  try {
    await adjustExamRecordScore(props.record.id, {
      newScore: reviewScore.value,
      comment: reviewComment.value || undefined,
    });
    message.success('批阅完成（已留痕）');
    emit('success');
    close();
  } catch {
    // 拦截器统一处理
  } finally {
    submitting.value = false;
  }
}
</script>

<template>
  <n-modal
    :show="visible"
    preset="card"
    title="批阅练习"
    :style="{ width: '880px' }"
    :mask-closable="false"
    @update:show="(v: boolean) => emit('update:visible', v)"
  >
    <n-spin :show="loading">
      <n-empty
        v-if="!loading && !detail"
        description="未加载到练习记录"
        class="my-8"
      />
      <template v-else>
        <!-- 1. 基本信息 -->
        <n-descriptions :column="2" bordered size="small">
          <n-descriptions-item label="题目">
            {{ record?.questionName || record?.questionTitle || '—' }}
          </n-descriptions-item>
          <n-descriptions-item label="学生">
            {{ record?.userRealName || record?.username || '—' }}
          </n-descriptions-item>
          <n-descriptions-item label="组织">
            {{ record?.orgName || '—' }}
          </n-descriptions-item>
          <n-descriptions-item label="主机">
            {{ record?.hostName || record?.hostIp || '—' }}
          </n-descriptions-item>
          <n-descriptions-item label="自动评分原始分">
            {{ record?.score ?? '—' }}
          </n-descriptions-item>
          <n-descriptions-item label="AI 建议分">
            {{ record?.aiScore ?? '—' }}
          </n-descriptions-item>
          <n-descriptions-item label="当前最终分">
            {{ record?.manualScore ?? record?.score ?? '—' }}
          </n-descriptions-item>
          <n-descriptions-item label="状态">
            <n-tag :type="statusType(record?.status)" size="small">
              {{ statusLabel(record?.status) }}
            </n-tag>
          </n-descriptions-item>
        </n-descriptions>

        <!-- 2. 学生提交截图 -->
        <h4 class="mb-2 mt-4 text-sm font-medium">学生提交截图</h4>
        <div v-if="screenshots.length > 0" class="flex flex-wrap gap-3">
          <n-image
            v-for="(img, i) in screenshots"
            :key="i"
            :src="img"
            width="140"
            height="90"
            object-fit="cover"
            preview
            class="rounded-md"
          />
        </div>
        <div v-else class="text-xs text-muted-foreground">未提交截图</div>

        <!-- 3. 终端输入输出回放 -->
        <h4 class="mb-2 mt-4 text-sm font-medium">终端输入输出回放</h4>
        <n-tabs type="line" size="small" animated>
          <n-tab-pane name="transcript" tab="终端会话（自动采集）">
            <pre
              v-if="transcript"
              class="max-h-72 overflow-auto rounded-md p-3 font-mono text-xs leading-5 whitespace-pre-wrap"
              style="background: #0d1117; color: #c9d1d9"
            >{{ transcript }}</pre>
            <n-empty v-else description="未采集到终端记录" class="my-4" />
          </n-tab-pane>
          <n-tab-pane name="output" tab="提交的运行结果">
            <pre
              v-if="detail?.submitOutput"
              class="max-h-72 overflow-auto rounded-md p-3 font-mono text-xs leading-5 whitespace-pre-wrap"
              style="background: #0d1117; color: #c9d1d9"
            >{{ detail?.submitOutput }}</pre>
            <n-empty v-else description="未提交运行结果" class="my-4" />
          </n-tab-pane>
        </n-tabs>

        <!-- 4. 批阅表单 -->
        <h4 class="mb-2 mt-4 text-sm font-medium">批阅</h4>
        <n-form label-placement="top">
          <n-form-item label="最终得分" required>
            <n-input-number
              v-model:value="reviewScore"
              :min="0"
              :max="100"
              style="width: 200px"
            />
          </n-form-item>
          <n-form-item label="评语/评价">
            <n-input
              v-model:value="reviewComment"
              type="textarea"
              :autosize="{ minRows: 3, maxRows: 6 }"
              placeholder="填写评语，学生可在批阅结果中看到"
            />
          </n-form-item>
        </n-form>
      </template>
    </n-spin>

    <template #action>
      <div class="flex w-full items-center justify-between gap-3">
        <div class="text-xs text-muted-foreground">
          批阅写入 manual_score 并留痕，自动评分原始分保留不受影响。
        </div>
        <div class="flex shrink-0 gap-2">
          <n-button @click="close">取消</n-button>
          <n-button type="primary" :loading="submitting" @click="handleSubmit">
            确认批阅
          </n-button>
        </div>
      </div>
    </template>
  </n-modal>
</template>
