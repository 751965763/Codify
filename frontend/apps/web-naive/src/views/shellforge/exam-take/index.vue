<script setup lang="ts">
defineOptions({ name: 'MyExam' });
import { computed, h, ref } from 'vue';
import { useRouter } from 'vue-router';
import { NButton, NIcon, NTag, NTooltip } from 'naive-ui';
import { useMessage } from 'naive-ui';
import dayjs from 'dayjs';
import { examApi, type ExamVO } from '#/api/shellforge/exam';
import { examSessionApi, type ExamSessionDTO } from '#/api/shellforge/exam-session';
import { PlayIcon, EyeIcon, RefreshIcon, TrophyIcon } from '../icons';

const message = useMessage();
const router = useRouter();

// ===================== 我的考试列表 =====================
const loading = ref(false);
const exams = ref<ExamVO[]>([]);

const EXAM_STATUS_MAP: Record<string, { label: string; type: 'default' | 'success' | 'warning' }> = {
  NOT_STARTED: { label: '未开始', type: 'default' },
  IN_PROGRESS: { label: '进行中', type: 'success' },
  ENDED: { label: '已结束', type: 'warning' },
};

const SESSION_STATUS_MAP: Record<string, { label: string; type: 'default' | 'success' | 'info' }> = {
  ENTERED: { label: '进行中', type: 'info' },
  SUBMITTED: { label: '已交卷', type: 'success' },
  AUTO_SUBMITTED: { label: '超时交卷', type: 'success' },
};

function examStatusTag(row: ExamVO) {
  const meta = EXAM_STATUS_MAP[row.examStatus] ?? { label: row.examStatus, type: 'default' as const };
  return h(NTag, { type: meta.type, size: 'small' }, () => meta.label);
}

function sessionStatusText(row: ExamVO) {
  if (!row.mySessionStatus) return '未进入';
  const meta = SESSION_STATUS_MAP[row.mySessionStatus];
  return meta ? meta.label : row.mySessionStatus;
}

async function loadExams() {
  loading.value = true;
  try {
    exams.value = (await examApi.listMyExams()) ?? [];
  } catch {
    // 拦截器统一处理
  } finally {
    loading.value = false;
  }
}

// ===================== 进入 / 继续考试 =====================
function canEnter(row: ExamVO) {
  return row.examStatus === 'IN_PROGRESS' && !row.mySessionStatus;
}

function canContinue(row: ExamVO) {
  return row.examStatus === 'IN_PROGRESS' && row.mySessionStatus === 'ENTERED';
}

function enterExam(row: ExamVO) {
  router.push(`/exam-taking/${row.id}`);
}

// ===================== 成绩查看（EXA-09） =====================
const resultVisible = ref(false);
const resultLoading = ref(false);
const resultSession = ref<ExamSessionDTO | null>(null);

async function viewResult(row: ExamVO) {
  if (!row.mySessionId) {
    message.warning('尚未参加该考试');
    return;
  }
  resultVisible.value = true;
  resultLoading.value = true;
  try {
    resultSession.value = await examSessionApi.getMyExamResult(row.mySessionId);
  } catch {
    resultVisible.value = false;
  } finally {
    resultLoading.value = false;
  }
}

function formatDT(v?: string) {
  return v ? dayjs(v).format('MM-DD HH:mm') : '—';
}

const columns = [
  { title: '考试名称', key: 'name', width: 180, ellipsis: { tooltip: true } },
  { title: '说明', key: 'description', ellipsis: { tooltip: true }, minWidth: 160 },
  {
    title: '时间窗口',
    key: 'startTime',
    width: 230,
    render: (row: ExamVO) => `${formatDT(row.startTime)} ~ ${formatDT(row.endTime)}`,
  },
  { title: '时长(分)', key: 'durationMin', width: 80, align: 'center' as const },
  { title: '试卷总分', key: 'totalScore', width: 80, align: 'center' as const },
  {
    title: '状态',
    key: 'examStatus',
    width: 90,
    align: 'center' as const,
    render: examStatusTag,
  },
  {
    title: '我的作答',
    key: 'mySessionStatus',
    width: 90,
    align: 'center' as const,
    render: (row: ExamVO) => {
      const text = sessionStatusText(row);
      const type = row.mySessionStatus === 'ENTERED' ? 'info' : row.mySessionStatus ? 'success' : 'default';
      return h(NTag, { type, size: 'small' }, () => text);
    },
  },
  {
    title: '成绩',
    key: 'myTotalScore',
    width: 90,
    align: 'center' as const,
    render: (row: ExamVO) => {
      if (row.myTotalScore == null) {
        return h('span', { class: 'text-gray-400' }, '—');
      }
      return h('span', { class: 'font-semibold text-green-600' }, String(row.myTotalScore));
    },
  },
  {
    title: '操作',
    key: 'action',
    width: 200,
    fixed: 'right' as const,
    render: (row: ExamVO) =>
      h('div', { class: 'flex items-center gap-2' }, [
        canEnter(row) || canContinue(row)
          ? h(
              NButton,
              { size: 'small', type: 'primary', onClick: () => enterExam(row) },
              () => [
                h(NIcon, { class: 'mr-1' }, () => h(PlayIcon)),
                canContinue(row) ? '继续考试' : '进入考试',
              ],
            )
          : h('span'),
        h(
          NTooltip,
          { trigger: 'hover' },
          {
            trigger: () =>
              h(
                NButton,
                {
                  text: true,
                  size: 'small',
                  disabled: !row.mySessionId,
                  onClick: () => viewResult(row),
                },
                () =>
                  row.myReviewStatus === 'DONE'
                    ? h(NIcon, null, () => h(EyeIcon))
                    : h(NIcon, null, () => h(TrophyIcon)),
              ),
            default: () =>
              row.myReviewStatus === 'DONE' ? '查看成绩' : '查看成绩（待批阅）',
          },
        ),
      ]),
  },
];

const pagination = computed(() => false);

// 初始化
loadExams();
</script>

<template>
  <div class="p-4">
    <div class="mb-4 flex items-center justify-between">
      <h2 class="text-lg font-medium">上机考试</h2>
      <n-button @click="loadExams">
        <template #icon><n-icon><RefreshIcon /></n-icon></template>
        刷新
      </n-button>
    </div>

    <n-data-table
      :columns="columns"
      :data="exams"
      :loading="loading"
      :row-key="(row: ExamVO) => row.id"
      :scroll-x="1100"
      :pagination="pagination"
    />

    <!-- 成绩抽屉（EXA-09） -->
    <n-drawer v-model:show="resultVisible" :width="620" placement="right">
      <n-drawer-content title="我的考试成绩" :native-scrollbar="true">
        <n-spin v-if="resultLoading" class="my-8" />
        <template v-else-if="resultSession">
          <n-descriptions :column="2" bordered size="small" class="mb-4">
            <n-descriptions-item label="考试">
              {{ resultSession.examName || '—' }}
            </n-descriptions-item>
            <n-descriptions-item label="总分">
              <span class="text-lg font-bold text-green-600">
                {{ resultSession.totalScore ?? '—' }}
              </span>
              <span class="text-gray-400"> / {{ resultSession.examTotalScore ?? '—' }}</span>
            </n-descriptions-item>
            <n-descriptions-item label="用时">
              {{
                resultSession.durationSec != null
                  ? `${Math.floor(resultSession.durationSec / 60)}分${resultSession.durationSec % 60}秒`
                  : '—'
              }}
            </n-descriptions-item>
            <n-descriptions-item label="批阅状态">
              <n-tag :type="resultSession.reviewStatus === 'DONE' ? 'success' : 'warning'" size="small">
                {{ resultSession.reviewStatus === 'DONE' ? '已批阅' : '待批阅' }}
              </n-tag>
            </n-descriptions-item>
          </n-descriptions>

          <n-descriptions v-if="resultSession.reviewComment" :column="1" bordered size="small" class="mb-4">
            <n-descriptions-item label="教师总评">
              {{ resultSession.reviewComment }}
            </n-descriptions-item>
          </n-descriptions>

          <h4 class="mb-2 text-sm font-medium">逐题得分</h4>
          <n-list size="small">
            <n-list-item v-for="(a, i) in resultSession.answers ?? []" :key="a.id">
              <div class="flex w-full items-center justify-between gap-3">
                <div class="flex min-w-0 items-center gap-2">
                  <span class="text-xs text-gray-400">#{{ i + 1 }}</span>
                  <n-tag :type="a.questionType === 'OBJECTIVE' ? 'info' : 'default'" size="small">
                    {{ a.questionType === 'OBJECTIVE' ? '客观题' : '上机题' }}
                  </n-tag>
                  <span class="truncate text-sm">{{ a.questionName || '—' }}</span>
                </div>
                <div class="shrink-0 text-right">
                  <div class="font-medium">
                    {{ a.finalScore ?? '—' }}
                    <span class="text-xs text-gray-400">/ {{ a.score ?? 0 }}</span>
                  </div>
                  <div v-if="a.manualComment" class="text-xs text-gray-500">
                    {{ a.manualComment }}
                  </div>
                </div>
              </div>
            </n-list-item>
          </n-list>
        </template>
        <n-empty v-else description="暂无成绩数据" />
      </n-drawer-content>
    </n-drawer>
  </div>
</template>
