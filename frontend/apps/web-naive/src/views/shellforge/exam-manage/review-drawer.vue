<script setup lang="ts">
defineOptions({ name: 'ExamReviewDrawer' });
import { computed, h, reactive, ref, watch } from 'vue';
import { NInput, NInputNumber, NTag } from 'naive-ui';
import type { ExamAnswerScoreVO, ExamResultVO } from '#/api/shellforge/exam';
import { examSessionApi, type ExamReviewAnswerItem } from '#/api/shellforge/exam-session';
import { examRecordApi } from '#/api/shellforge/exam-record';
import type { GradeResultDTO } from '#/api/shellforge/exam-grade';
import GradeResultModal from '#/views/shellforge/components/GradeResultModal.vue';

const props = defineProps<{
  show: boolean;
  result: ExamResultVO | null;
}>();

const emit = defineEmits<{
  (e: 'update:show', v: boolean): void;
  (e: 'saved'): void;
}>();

const saving = ref(false);
const reviewComment = ref('');

/** 批阅条目：answerId → {manualScore, manualComment} */
const reviewItems = reactive<Record<number, { manualScore: number | null; manualComment: string }>>({});

/** 明细弹窗（复用 GradeResultModal 渲染上机题自动评分明细） */
const detailVisible = ref(false);
const detailResult = ref<GradeResultDTO | null>(null);

/** V12：终端作答记录弹窗（学生输入的命令与运行输出） */
const recordVisible = ref(false);
const recordLoading = ref(false);
const recordText = ref('');
const recordTitle = ref('');

/** 拉取该题的终端会话记录并展示（学生交卷时上报的 xterm buffer 快照） */
async function openRecord(a: ExamAnswerScoreVO) {
  if (!a.recordId) return;
  recordTitle.value = `作答记录：${a.questionName || `#${a.questionRefId}`}`;
  recordVisible.value = true;
  recordLoading.value = true;
  recordText.value = '';
  try {
    const res = await examRecordApi.getExamRecordTranscript(a.recordId);
    recordText.value = res?.transcript || '';
  } catch {
    // 拦截器统一处理
  } finally {
    recordLoading.value = false;
  }
}

watch(
  () => props.show,
  (v) => {
    if (v && props.result) {
      reviewComment.value = '';
      Object.keys(reviewItems).forEach((k) => delete reviewItems[Number(k)]);
      (props.result.answers ?? []).forEach((a) => {
        reviewItems[a.answerId ?? 0] = {
          manualScore: a.manualScore ?? null,
          manualComment: '',
        };
      });
    }
  },
);

const answers = computed<ExamAnswerScoreVO[]>(() => props.result?.answers ?? []);

/** 建议均分快捷填充：把所有未定分上机题填为建议分 */
function fillWithSuggested() {
  answers.value.forEach((a) => {
    if (a.questionType === 'HANDS_ON' && a.autoScore != null && a.answerId) {
      reviewItems[a.answerId]!.manualScore = a.autoScore;
    }
  });
}

/** 解析上机题自动评分明细 → 构造 GradeResultDTO 供 GradeResultModal 渲染 */
function openDetail(a: ExamAnswerScoreVO) {
  if (!a.autoDetail) return;
  try {
    const parsed = JSON.parse(a.autoDetail) as {
      matched: number;
      total: number;
      rate: number;
      details: Array<{ expected: string; actual: string; match: boolean }>;
    };
    detailResult.value = {
      recordId: 0,
      score: a.autoScore ?? 0,
      totalScore: a.score ?? 0,
      matched: parsed.matched,
      total: parsed.total,
      rate: parsed.rate,
      status: 'GRADED',
      details: parsed.details,
    };
    detailVisible.value = true;
  } catch {
    // 明细解析失败时静默
  }
}

async function handleSave() {
  if (!props.result) return;
  const items: ExamReviewAnswerItem[] = [];
  for (const a of answers.value) {
    const item = reviewItems[a.answerId ?? 0];
    if (!item) continue;
    // 未打分的题目跳过（不覆盖既有 final_score）
    if (item.manualScore == null) continue;
    items.push({
      answerId: a.answerId!,
      manualScore: item.manualScore,
      manualComment: item.manualComment || undefined,
    });
  }
  if (items.length === 0) {
    // 无改分项但填写了总评语：也允许提交（仅更新评语）
    if (!reviewComment.value) {
      // eslint-disable-next-line no-console
      console.warn('未填写任何批阅内容');
    }
  }
  saving.value = true;
  try {
    await examSessionApi.reviewExamSession(props.result.sessionId, {
      answers: items,
      reviewComment: reviewComment.value || undefined,
    });
    emit('saved');
    emit('update:show', false);
  } catch {
    // 拦截器统一处理
  } finally {
    saving.value = false;
  }
}

function questionTypeTag(a: ExamAnswerScoreVO) {
  return a.questionType === 'OBJECTIVE'
    ? h(NTag, { size: 'small', type: 'info' }, () => '客观题')
    : h(NTag, { size: 'small', type: 'default' }, () => '上机题');
}

function formatDuration(sec?: number) {
  if (sec == null) return '—';
  return `${Math.floor(sec / 60)}分${sec % 60}秒`;
}
</script>

<template>
  <n-drawer
    :show="show"
    :width="720"
    placement="right"
    @update:show="(v: boolean) => emit('update:show', v)"
  >
    <n-drawer-content title="批阅答卷" :native-scrollbar="true">
      <template v-if="result">
        <n-descriptions :column="3" bordered size="small" class="mb-4">
          <n-descriptions-item label="学号">{{ result.username || '—' }}</n-descriptions-item>
          <n-descriptions-item label="姓名">{{ result.realName || '—' }}</n-descriptions-item>
          <n-descriptions-item label="组织">{{ result.orgName || '—' }}</n-descriptions-item>
          <n-descriptions-item label="用时">{{ formatDuration(result.durationSec) }}</n-descriptions-item>
          <n-descriptions-item label="当前总分">
            {{ result.totalScore != null ? result.totalScore : '—' }}
          </n-descriptions-item>
          <n-descriptions-item label="批阅状态">
            <n-tag :type="result.reviewStatus === 'DONE' ? 'success' : 'warning'" size="small">
              {{ result.reviewStatus === 'DONE' ? '已批阅' : '待批阅' }}
            </n-tag>
          </n-descriptions-item>
        </n-descriptions>

        <div class="mb-2 flex items-center justify-between">
          <h4 class="text-sm font-medium">逐题批阅</h4>
          <n-button size="tiny" @click="fillWithSuggested">上机题填入建议分</n-button>
        </div>

        <n-list size="small" class="mb-4">
          <n-list-item v-for="a in answers" :key="a.answerId ?? a.questionRefId">
            <div class="w-full">
              <div class="mb-1 flex items-center gap-2">
                <n-tag :type="a.questionType === 'OBJECTIVE' ? 'info' : 'default'" size="small">
                  {{ a.questionType === 'OBJECTIVE' ? '客观题' : '上机题' }}
                </n-tag>
                <span class="truncate text-sm">{{ a.questionName || '—' }}</span>
                <span class="ml-auto text-xs text-gray-500">满分 {{ a.score ?? 0 }}</span>
              </div>
              <div class="flex flex-wrap items-center gap-3">
                <span class="text-xs text-gray-500">
                  自动分：{{ a.autoScore != null ? a.autoScore : '—' }}
                </span>
                <span class="text-xs text-gray-500">
                  最终分：{{ a.finalScore != null ? a.finalScore : '—' }}
                </span>
                <n-button
                  v-if="a.questionType === 'HANDS_ON' && a.autoDetail"
                  text
                  size="tiny"
                  type="primary"
                  @click="openDetail(a)"
                >
                  查看评分明细
                </n-button>
                <n-button
                  v-if="a.questionType === 'HANDS_ON' && a.recordId"
                  text
                  size="tiny"
                  type="primary"
                  @click="openRecord(a)"
                >
                  查看作答记录
                </n-button>
                <div class="ml-auto flex items-center gap-2">
                  <span class="text-xs text-gray-500">批阅分</span>
                  <NInputNumber
                    v-if="a.answerId"
                    v-model:value="reviewItems[a.answerId]!.manualScore"
                    size="small"
                    :min="0"
                    :max="a.score ?? 100"
                    style="width: 100px"
                    :clearable="true"
                  />
                  <NInput
                    v-if="a.answerId"
                    v-model:value="reviewItems[a.answerId]!.manualComment"
                    size="small"
                    placeholder="评语"
                    style="width: 160px"
                  />
                </div>
              </div>
            </div>
          </n-list-item>
        </n-list>

        <n-form-item label="总评语">
          <n-input
            v-model:value="reviewComment"
            type="textarea"
            :autosize="{ minRows: 2, maxRows: 4 }"
            placeholder="总评语（可选，学生可见）"
          />
        </n-form-item>

        <div class="flex justify-end gap-3">
          <n-button @click="emit('update:show', false)">取消</n-button>
          <n-button type="primary" :loading="saving" @click="handleSave">提交批阅</n-button>
        </div>
      </template>
      <n-empty v-else description="无批阅数据" />
    </n-drawer-content>
  </n-drawer>

  <!-- 复用练习评分明细渲染 -->
  <GradeResultModal
    :visible="detailVisible"
    :result="detailResult"
    @close="detailVisible = false"
  />

  <!-- V12：终端作答记录（学生输入的命令与运行输出） -->
  <n-modal
    v-model:show="recordVisible"
    :title="recordTitle"
    preset="card"
    :style="{ width: '760px' }"
  >
    <n-spin :show="recordLoading">
      <pre
        v-if="recordText"
        class="max-h-[60vh] overflow-auto rounded bg-[#1e1e1e] p-3 font-mono text-xs leading-5 text-gray-100 whitespace-pre-wrap break-all"
      >{{ recordText }}</pre>
      <n-empty v-else-if="!recordLoading" description="无作答记录（学生作答时未产生终端内容）" />
    </n-spin>
  </n-modal>
</template>
