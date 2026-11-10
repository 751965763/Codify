<script setup lang="ts">
defineOptions({ name: 'ExamRecords' });
import { computed, h, ref, resolveDirective, withDirectives } from 'vue';
import { useRoute } from 'vue-router';
import { NButton, NIcon, NTag, NTooltip, useDialog, useMessage } from 'naive-ui';
import {
  examRecordApi,
  type ExamRecordDTO,
  type ScoreAdjustLogDTO,
} from '#/api/shellforge/exam-record';
import { examQuestionApi, type ExamQuestionDTO } from '#/api/shellforge/exam-question';
import { listOrganizations, type OrganizationDTO } from '#/api/system/organization';
import dayjs from 'dayjs';
import {
  RefreshIcon,
  EyeIcon,
  RobotIcon,
  CheckCircleFilledIcon,
  CloseCircleFilledIcon,
  EditIcon,
  ListIcon,
  SearchIcon,
} from '../icons';

const accessDirective = resolveDirective('access');
const message = useMessage();
const dialog = useDialog();
const route = useRoute();

// ===================== 教师筛选（EXR-01/02，v-access 控制仅教师可见） =====================
const filterQuestionId = ref<number | undefined>(undefined);
const filterOrgId = ref<number | undefined>(undefined);
const userKeyword = ref('');
const questionOptions = ref<{ label: string; value: number }[]>([]);
const orgOptions = ref<{ label: string; value: number }[]>([]);

/** 路由带 ?questionId= 时进入按题下钻视角（EXR-02，题目列表页跳转入口） */
const routeQuestionId = Number(route.query.questionId ?? 0);

const teacherFilterActive = computed(
  () =>
    routeQuestionId > 0
    || filterQuestionId.value != null
    || filterOrgId.value != null
    || (userKeyword.value ?? '').trim().length > 0,
);

async function loadTeacherFilterOptions() {
  try {
    const res: any = await examQuestionApi.listExamQuestions({ page: 1, size: 500 });
    const qs: ExamQuestionDTO[] = res?.records ?? [];
    questionOptions.value = qs.map((q) => ({ label: q.name || q.title, value: q.id }));
  } catch {
    // 拦截器统一处理
  }
  try {
    const orgs = (await listOrganizations()) ?? [];
    orgOptions.value = orgs.map((o) => ({ label: o.name, value: o.id }));
  } catch {
    // 拦截器统一处理
  }
}

// ===================== 列表 =====================
const loading = ref(false);
const dataSource = ref<ExamRecordDTO[]>([]);
const total = ref(0);
const current = ref(1);
const pageSize = ref(20);

async function loadData() {
  loading.value = true;
  try {
    let res: any;
    if (teacherFilterActive.value) {
      // 教师多维查询（题目/组织/学生关键字；数据范围由后端按教师组织收敛）
      res = await examRecordApi.searchExamRecords({
        page: current.value,
        size: pageSize.value,
        questionId: routeQuestionId > 0 ? routeQuestionId : filterQuestionId.value,
        orgId: filterOrgId.value,
        userKeyword: userKeyword.value || undefined,
      });
    } else {
      res = await examRecordApi.pageExamRecords({
        page: current.value,
        size: pageSize.value,
      });
    }
    dataSource.value = res?.records ?? [];
    total.value = res?.total ?? 0;
  } catch {
    // 拦截器统一处理
  } finally {
    loading.value = false;
  }
}

function handleSearch() {
  current.value = 1;
  loadData();
}

function handlePageChange(page: number, size: number) {
  current.value = page;
  pageSize.value = size;
  loadData();
}

const pagination = computed(() => ({
  page: current.value,
  pageSize: pageSize.value,
  itemCount: total.value,
  showSizePicker: true,
  pageSizes: [10, 20, 50],
  prefix: ({ itemCount }: { itemCount: number }) => `共 ${itemCount} 条记录`,
}));

// ===================== 详情抽屉 =====================
const detailVisible = ref(false);
const detailRecord = ref<ExamRecordDTO | null>(null);

interface ScoreDetail {
  matched: number;
  total: number;
  rate: number;
  details: Array<{ expected: string; actual: string; match: boolean }>;
}

/** AI 评分详情（V7 新增） */
interface AiScoreDetail {
  score: number;
  maxScore: number;
  comment: string;
  deductions: Array<{ reason: string; points: number }>;
}

function openDetail(record: ExamRecordDTO) {
  detailRecord.value = record;
  detailVisible.value = true;
}

function parseScoreDetail(json: string | undefined): ScoreDetail | null {
  if (!json) return null;
  try {
    return JSON.parse(json);
  } catch {
    return null;
  }
}

/** 解析 AI 评分明细 JSON */
function parseAiScoreDetail(): AiScoreDetail | null {
  if (!detailRecord.value) return null;
  const record = detailRecord.value as any;
  const json = record.aiScoreDetail;
  if (!json) return null;
  try {
    return JSON.parse(json);
  } catch {
    return null;
  }
}

const scoreDetailParsed = (): ScoreDetail | null => {
  if (!detailRecord.value) return null;
  return parseScoreDetail(detailRecord.value.scoreDetail);
};

const detailData = computed(() =>
  (scoreDetailParsed()?.details ?? []).map((d, i) => ({
    ...d,
    key: i,
    idx: i + 1,
  })),
);

const detailColumns = [
  { title: '序号', key: 'idx', width: 60 },
  {
    title: '期望命令',
    key: 'expected',
    render: (row: any) => h('code', { class: 'text-xs' }, row.expected),
  },
  {
    title: '实际命令',
    key: 'actual',
    render: (row: any) => {
      if (row.actual) {
        return h(
          'code',
          { class: ['text-xs', row.match ? 'text-green-600' : 'text-red-600'] },
          row.actual,
        );
      }
      return h('span', { class: 'text-xs text-gray-400 italic' }, '（无输入）');
    },
  },
  {
    title: '结果',
    key: 'result',
    width: 60,
    align: 'center' as const,
    render: (row: any) =>
      row.match
        ? h(
            NIcon,
            { size: 18, style: 'color: #22c55e' },
            () => h(CheckCircleFilledIcon),
          )
        : h(
            NIcon,
            { size: 18, style: 'color: #ef4444' },
            () => h(CloseCircleFilledIcon),
          ),
  },
];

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

const aiDeductions = computed(() => parseAiScoreDetail()?.deductions ?? []);

// ===================== V11 教师改分（EXR-04） =====================
const adjustVisible = ref(false);
const adjustRecord = ref<ExamRecordDTO | null>(null);
const adjustSubmitting = ref(false);
const adjustForm = ref<{ newScore: number | null; comment: string }>({
  newScore: null,
  comment: '',
});

function openAdjust(record: ExamRecordDTO) {
  adjustRecord.value = record;
  adjustForm.value = {
    newScore: record.manualScore ?? record.score ?? null,
    comment: record.adjustComment ?? '',
  };
  adjustVisible.value = true;
}

async function submitAdjust() {
  if (!adjustRecord.value) return;
  if (adjustForm.value.newScore == null) {
    message.warning('请输入新分数');
    return;
  }
  adjustSubmitting.value = true;
  try {
    await examRecordApi.adjustExamRecordScore(adjustRecord.value.id, {
      newScore: adjustForm.value.newScore,
      comment: adjustForm.value.comment || undefined,
    });
    message.success('改分成功（已留痕）');
    adjustVisible.value = false;
    loadData();
  } catch {
    // 拦截器统一处理
  } finally {
    adjustSubmitting.value = false;
  }
}

// ===================== V11 改分留痕（EXR-05 修改历史） =====================
const historyVisible = ref(false);
const historyLogs = ref<ScoreAdjustLogDTO[]>([]);
const historyRecord = ref<ExamRecordDTO | null>(null);
const historyLoading = ref(false);

async function openHistory(record: ExamRecordDTO) {
  historyRecord.value = record;
  historyVisible.value = true;
  historyLoading.value = true;
  try {
    historyLogs.value = (await examRecordApi.listExamRecordAdjustLogs(record.id)) ?? [];
  } catch {
    // 拦截器统一处理
  } finally {
    historyLoading.value = false;
  }
}

// ===================== V11 重跑自动评分（EXR-07，P1） =====================
function handleRegrade(record: ExamRecordDTO) {
  dialog.warning({
    title: '重新核对打分',
    content: '将基于可重放的命令记录重新执行自动评分，结果作为「建议分」写入，不覆盖当前得分与教师改分。继续？',
    positiveText: '重跑评分',
    negativeText: '取消',
    async onPositiveClick() {
      try {
        const result = await examRecordApi.regradeExamRecord(record.id);
        message.success(`重跑完成：建议分 ${result.score}/${result.totalScore}（匹配 ${result.matched}/${result.total}）`);
        loadData();
      } catch {
        // 拦截器统一处理（无可重放命令时后端返回明确错误）
      }
    },
  });
}

// ===================== 表格列 =====================
const columns = [
  { title: '题目名称', key: 'questionName', width: 160 },
  {
    title: '题目要求',
    key: 'questionTitle',
    ellipsis: true,
    minWidth: 200,
  },
  { title: '主机', key: 'hostName', width: 120, ellipsis: true },
  { title: '用户', key: 'username', width: 100, ellipsis: true },
  {
    title: '组织',
    key: 'orgName',
    width: 110,
    ellipsis: true,
    render: (row: any) =>
      row.orgName
        ? h('span', { class: 'text-xs' }, row.orgName)
        : h('span', { class: 'text-gray-400' }, '—'),
  },
  {
    title: '得分',
    key: 'score',
    width: 80,
    align: 'center' as const,
    sorter: (a: ExamRecordDTO, b: ExamRecordDTO) =>
      (a.score ?? -1) - (b.score ?? -1),
    render: (row: any) => {
      // 展示分 = COALESCE(manual_score, score)；教师改过分的记录打星标
      const shown = row.displayScore ?? row.manualScore ?? row.score;
      if (shown == null) return h('span', { class: 'text-gray-400' }, '—');
      const threshold = (row.totalScore || 60) * 0.8;
      return h(
        'span',
        {
          class: shown >= threshold ? 'font-semibold text-green-600' : 'text-orange-600',
          title: row.manualScore != null ? `教师改分（自动分 ${row.score ?? '—'}）` : undefined,
        },
        row.manualScore != null ? `${shown} *` : String(shown),
      );
    },
  },
  {
    title: 'AI',
    key: 'aiScore',
    width: 80,
    align: 'center' as const,
    render: (row: any) => {
      if (row.aiScore == null)
        return h('span', { class: 'text-gray-400' }, '—');
      return h(
        NTag,
        {
          size: 'small',
          color: { color: 'rgba(168,85,247,0.1)', textColor: '#9333ea' },
        },
        {
          icon: () => h(NIcon, null, () => h(RobotIcon)),
          default: () => String(row.aiScore),
        },
      );
    },
  },
  {
    title: '状态',
    key: 'status',
    width: 100,
    align: 'center' as const,
    render: (row: any) =>
      h(NTag, { type: statusType(row.status), size: 'small' }, () =>
        statusLabel(row.status),
      ),
  },
  {
    title: '提交时间',
    key: 'endTime',
    width: 170,
    align: 'center' as const,
    sorter: (a: ExamRecordDTO, b: ExamRecordDTO) =>
      (a.endTime || '').localeCompare(b.endTime || ''),
    render: (row: any) =>
      row.endTime
        ? dayjs(row.endTime).format('YYYY-MM-DD HH:mm:ss')
        : h('span', { class: 'text-gray-400' }, '—'),
  },
  {
    title: '操作',
    key: 'action',
    width: 170,
    fixed: 'right' as const,
    render: (row: ExamRecordDTO) =>
      h('div', { class: 'flex items-center gap-1' }, [
        h(
          NTooltip,
          { trigger: 'hover' },
          {
            trigger: () =>
              withDirectives(
                h(
                  NButton,
                  { text: true, size: 'small', onClick: () => openDetail(row) },
                  () => h(NIcon, null, () => h(EyeIcon)),
                ),
                [[accessDirective, 'exam:record:list']],
              ),
            default: () => '查看详情',
          },
        ),
        h(
          NTooltip,
          { trigger: 'hover' },
          {
            trigger: () =>
              withDirectives(
                h(
                  NButton,
                  { text: true, type: 'primary', size: 'small', onClick: () => openAdjust(row) },
                  () => h(NIcon, null, () => h(EditIcon)),
                ),
                [[accessDirective, 'exam:record:adjust']],
              ),
            default: () => '改分',
          },
        ),
        h(
          NTooltip,
          { trigger: 'hover' },
          {
            trigger: () =>
              withDirectives(
                h(
                  NButton,
                  { text: true, size: 'small', onClick: () => openHistory(row) },
                  () => h(NIcon, null, () => h(ListIcon)),
                ),
                [[accessDirective, 'exam:record:adjust']],
              ),
            default: () => '修改历史',
          },
        ),
        h(
          NTooltip,
          { trigger: 'hover' },
          {
            trigger: () =>
              withDirectives(
                h(
                  NButton,
                  { text: true, type: 'info', size: 'small', onClick: () => handleRegrade(row) },
                  () => h(NIcon, null, () => h(RobotIcon)),
                ),
                [[accessDirective, 'exam:grade']],
              ),
            default: () => '重跑自动评分',
          },
        ),
      ]),
  },
];

// 初始化（教师筛选下拉数据按需加载；?questionId= 下钻）
if (routeQuestionId > 0) {
  filterQuestionId.value = routeQuestionId;
}
loadTeacherFilterOptions();
loadData();
</script>

<template>
  <div class="p-4">
    <div class="mb-4 flex items-center justify-between">
      <h2 class="text-lg font-medium">练习记录</h2>
      <n-tooltip>
        <template #trigger>
          <n-button v-access="'exam:record:list'" @click="loadData">
            <template #icon><n-icon><RefreshIcon /></n-icon></template>
            刷新
          </n-button>
        </template>
        刷新
      </n-tooltip>
    </div>

    <!-- 教师多维筛选（EXR-01/02，仅拥有改分权限的教师可见） -->
    <div
      v-access="'exam:record:adjust'"
      class="mb-4 flex flex-wrap items-center gap-3"
    >
      <n-select
        v-model:value="filterQuestionId"
        :options="questionOptions"
        placeholder="按题目筛选"
        clearable
        filterable
        style="width: 260px"
      />
      <n-select
        v-model:value="filterOrgId"
        :options="orgOptions"
        placeholder="按组织筛选"
        clearable
        filterable
        style="width: 180px"
      />
      <n-input
        v-model:value="userKeyword"
        placeholder="学生姓名/学号关键字"
        clearable
        style="width: 200px"
        @keydown.enter="handleSearch"
      />
      <n-button @click="handleSearch">
        <template #icon><n-icon><SearchIcon /></n-icon></template>
        查询
      </n-button>
      <span v-if="routeQuestionId > 0" class="text-xs text-gray-500">
        按题目下钻视图（题目 #{{ routeQuestionId }}）
      </span>
    </div>

    <n-data-table
      :columns="columns"
      :data="dataSource"
      :loading="loading"
      :row-key="(row: ExamRecordDTO) => row.id"
      :scroll-x="1000"
      remote
      :pagination="pagination"
      @update:page="(p) => handlePageChange(p, pageSize)"
      @update:page-size="(s) => handlePageChange(1, s)"
    />

    <!-- 详情抽屉 -->
    <n-drawer v-model:show="detailVisible" :width="600" placement="right">
      <n-drawer-content title="练习记录详情" :native-scrollbar="true">
        <template v-if="detailRecord">
          <n-descriptions :column="1" bordered size="small" class="mb-4">
            <n-descriptions-item label="题目">
              {{ detailRecord.questionTitle || '—' }}
            </n-descriptions-item>
            <n-descriptions-item label="主机">
              {{ detailRecord.hostName || detailRecord.hostIp || '—' }}
            </n-descriptions-item>
            <n-descriptions-item label="用户">
              {{ detailRecord.username || '—' }}
            </n-descriptions-item>
            <n-descriptions-item label="原有得分">
              <span class="text-lg font-bold">
                {{ detailRecord.score != null ? detailRecord.score : '未评分' }}
              </span>
            </n-descriptions-item>
            <!-- V7 新增：AI 得分 -->
            <n-descriptions-item label="AI 得分">
              <span
                v-if="detailRecord.aiScore != null"
                class="inline-flex items-center gap-1 text-lg font-bold text-purple-600"
              >
                <n-icon><RobotIcon /></n-icon>{{ detailRecord.aiScore }}
              </span>
              <span v-else class="text-gray-400">未进行 AI 评分</span>
            </n-descriptions-item>
            <n-descriptions-item label="状态">
              <n-tag :type="statusType(detailRecord.status)" size="small">
                {{ statusLabel(detailRecord.status) }}
              </n-tag>
            </n-descriptions-item>
            <n-descriptions-item label="开始时间">
              {{
                detailRecord.startTime
                  ? dayjs(detailRecord.startTime).format('YYYY-MM-DD HH:mm:ss')
                  : '—'
              }}
            </n-descriptions-item>
            <n-descriptions-item label="提交时间">
              {{
                detailRecord.endTime
                  ? dayjs(detailRecord.endTime).format('YYYY-MM-DD HH:mm:ss')
                  : '—'
              }}
            </n-descriptions-item>
            <n-descriptions-item label="耗时">
              {{
                detailRecord.durationSec != null
                  ? `${Math.floor(detailRecord.durationSec / 60)}分${detailRecord.durationSec % 60}秒`
                  : '—'
              }}
            </n-descriptions-item>
            <n-descriptions-item v-if="scoreDetailParsed()" label="匹配率">
              <n-progress
                :percentage="Math.round((scoreDetailParsed()?.rate ?? 0) * 100)"
                :height="8"
                style="width: 200px"
              />
            </n-descriptions-item>
          </n-descriptions>

          <!-- 原有评分明细 -->
          <template v-if="scoreDetailParsed()">
            <h4 class="mb-2 text-sm font-medium">
              评分明细（期望命令 vs 实际命令）
            </h4>
            <n-data-table
              :columns="detailColumns"
              :data="detailData"
              :pagination="false"
              size="small"
              :max-height="200"
            />
          </template>

          <template v-else-if="detailRecord.status === 'GRADED'">
            <n-empty description="暂无评分明细" class="mt-4" />
          </template>

          <!-- ==================== V7 新增：AI 评分区域 ==================== -->
          <n-divider v-if="detailRecord.aiScore != null" class="!my-4">
            AI 智能评分
          </n-divider>

          <template v-if="detailRecord.aiScore != null && parseAiScoreDetail()">
            <div class="mb-3 flex items-center gap-4">
              <div class="text-center">
                <div class="text-3xl font-bold text-purple-600">
                  {{ parseAiScoreDetail()?.score }}
                </div>
                <div class="text-xs text-gray-400">
                  AI 得分 / {{ parseAiScoreDetail()?.maxScore }}
                </div>
              </div>
              <div class="flex-1">
                <p class="text-sm leading-relaxed text-gray-700">
                  {{ parseAiScoreDetail()?.comment }}
                </p>
              </div>
            </div>

            <!-- AI 扣分项 -->
            <template v-if="aiDeductions.length > 0">
              <h4 class="mb-2 text-xs font-medium text-gray-500">AI 扣分项</h4>
              <n-list size="small">
                <n-list-item v-for="(item, i) in aiDeductions" :key="i">
                  <div class="flex w-full items-center justify-between">
                    <span class="text-sm">{{ item.reason }}</span>
                    <n-tag type="error" size="small">{{ item.points }} 分</n-tag>
                  </div>
                </n-list-item>
              </n-list>
            </template>
          </template>

          <template v-else-if="detailRecord.status !== 'IN_PROGRESS'">
            <n-empty description="尚无评分结果" class="mt-4" />
          </template>

          <!-- V11：教师改分信息 -->
          <template v-if="detailRecord.manualScore != null">
            <n-divider class="!my-4">教师改分</n-divider>
            <n-alert type="info" class="mb-3">
              最终得分 {{ detailRecord.manualScore }}（自动评分原始分
              {{ detailRecord.score ?? '—' }}）
              <span v-if="detailRecord.adjustComment">
                ，批注：{{ detailRecord.adjustComment }}
              </span>
            </n-alert>
          </template>
        </template>
      </n-drawer-content>
    </n-drawer>

    <!-- V11 改分弹窗（EXR-04） -->
    <n-modal
      v-model:show="adjustVisible"
      title="重新核对打分"
      preset="dialog"
      positive-text="确认改分"
      negative-text="取消"
      :positive-button-props="{ loading: adjustSubmitting, type: 'primary' }"
      :style="{ width: '440px' }"
      :mask-closable="false"
      @positive-click="submitAdjust"
      @negative-click="() => (adjustVisible = false)"
    >
      <template v-if="adjustRecord">
        <n-descriptions :column="1" bordered size="small" class="mb-3">
          <n-descriptions-item label="题目">
            {{ adjustRecord.questionName || adjustRecord.questionTitle || '—' }}
          </n-descriptions-item>
          <n-descriptions-item label="学生">
            {{ adjustRecord.username || '—' }}
          </n-descriptions-item>
          <n-descriptions-item label="自动评分原始分">
            {{ adjustRecord.score != null ? adjustRecord.score : '未评分' }}
          </n-descriptions-item>
          <n-descriptions-item v-if="adjustRecord.aiScore != null" label="重跑建议分">
            {{ adjustRecord.aiScore }}
          </n-descriptions-item>
        </n-descriptions>
        <n-form label-placement="top">
          <n-form-item label="最终得分" required>
            <n-input-number
              v-model:value="adjustForm.newScore"
              :min="0"
              :max="100"
              style="width: 100%"
            />
          </n-form-item>
          <n-form-item label="批注">
            <n-input
              v-model:value="adjustForm.comment"
              type="textarea"
              :autosize="{ minRows: 2, maxRows: 4 }"
              placeholder="改分批注（可选，留痕）"
            />
          </n-form-item>
        </n-form>
        <div class="text-xs text-gray-500">
          改分写入 manual_score 并留痕，自动评分原始分保留不受影响。
        </div>
      </template>
    </n-modal>

    <!-- V11 修改历史弹窗（EXR-05） -->
    <n-modal
      v-model:show="historyVisible"
      title="改分历史"
      preset="card"
      :style="{ width: '560px' }"
    >
      <n-spin :show="historyLoading">
        <n-list v-if="historyLogs.length > 0" size="small">
          <n-list-item v-for="log in historyLogs" :key="log.id">
            <div class="flex w-full items-center justify-between gap-3">
              <div class="flex-1">
                <div class="text-sm">
                  <b>{{ log.oldScore ?? '—' }}</b> → <b>{{ log.newScore ?? '—' }}</b>
                </div>
                <div v-if="log.comment" class="text-xs text-gray-500">{{ log.comment }}</div>
              </div>
              <div class="text-right text-xs text-gray-400">
                <div>{{ log.operatorName || '未知操作人' }}</div>
                <div>{{ dayjs(log.createdAt).format('YYYY-MM-DD HH:mm:ss') }}</div>
              </div>
            </div>
          </n-list-item>
        </n-list>
        <n-empty v-else description="暂无改分记录" />
      </n-spin>
    </n-modal>
  </div>
</template>
