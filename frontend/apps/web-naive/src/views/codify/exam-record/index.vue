<script setup lang="ts">
defineOptions({ name: 'ExamRecords' });
import { computed, h, ref, resolveDirective, withDirectives } from 'vue';
import type { VNode } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { NButton, NIcon, NTag, NTooltip, useDialog, useMessage } from 'naive-ui';
import { useAccessStore, useUserStore } from '@vben/stores';
import {
  deletePractice,
  examRecordApi,
  revokePractice,
  type ExamRecordDTO,
  type ScoreAdjustLogDTO,
} from '#/api/codify/exam-record';
import { examQuestionApi, type ExamQuestionDTO } from '#/api/codify/exam-question';
import { listOrganizations } from '#/api/system/organization';
import dayjs from 'dayjs';
import {
  RefreshIcon,
  EyeIcon,
  CodeIcon,
  UnlinkIcon,
  RobotIcon,
  CheckCircleFilledIcon,
  CloseCircleFilledIcon,
  EditIcon,
  DeleteIcon,
  ListIcon,
  SearchIcon,
} from '../icons';
import PracticeCodeViewer from './components/PracticeCodeViewer.vue';
import ReviewModal from './review-modal.vue';

const accessDirective = resolveDirective('access');

/** access 指令解析失败时兜底：直接返回未包裹指令的 vnode（保证按钮可渲染） */
function withAccess(vnode: VNode, code: string) {
  return accessDirective ? withDirectives(vnode, [[accessDirective, code]]) : vnode;
}
const message = useMessage();
const dialog = useDialog();
const route = useRoute();
const router = useRouter();
const userStore = useUserStore();
const accessStore = useAccessStore();
const currentUserId = computed(() => Number(userStore.userInfo?.userId) || 0);
const canAdjustRecords = computed(() =>
  accessStore.accessCodes.includes('exam:record:adjust'),
);

function isOwnPractice(record: ExamRecordDTO) {
  return currentUserId.value > 0 && record.userId === currentUserId.value;
}

// ===================== 提交代码回看（多文件 + 预览，替代直接进入终端工作台） =====================
const codeVisible = ref(false);
const codeRecord = ref<ExamRecordDTO | null>(null);

function openSubmittedCode(record: ExamRecordDTO) {
  if (!record.workspaceId) return;
  codeRecord.value = record;
  codeVisible.value = true;
}

/** 保留原入口：进入编程工作台（终端 / IDE）查看工作区当前内容 */
function openWorkspaceReview(record: ExamRecordDTO | null) {
  if (!record?.workspaceId) return;
  router.push(
    `/workspace/${record.workspaceId}?recordId=${record.id}&questionId=${record.questionId}&review=1&fullscreen=1`,
  );
}

function handleRevoke(record: ExamRecordDTO) {
  dialog.warning({
    title: '撤回练习',
    content: '撤回后教师将看不到这条记录，你仍可再次修改并重新提交。确定撤回吗？',
    positiveText: '撤回',
    negativeText: '取消',
    async onPositiveClick() {
      try {
        await revokePractice(record.id);
        message.success('练习已撤回');
        loadData();
      } catch {
        // 拦截器统一处理
      }
    },
  });
}

function handleDelete(record: ExamRecordDTO) {
  dialog.warning({
    title: '删除练习记录',
    content: '删除后无法恢复，但工作区和代码快照会保留。确定删除吗？',
    positiveText: '删除',
    negativeText: '取消',
    async onPositiveClick() {
      try {
        await deletePractice(record.id);
        message.success('练习记录已删除');
        if (dataSource.value.length === 1 && current.value > 1) {
          current.value -= 1;
        }
        loadData();
      } catch {
        // 拦截器统一处理
      }
    },
  });
}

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
    const res: any = await examQuestionApi.listExamQuestions({ current: 1, size: 100 });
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
        current: current.value,
        size: pageSize.value,
        questionId: routeQuestionId > 0 ? routeQuestionId : filterQuestionId.value,
        orgId: filterOrgId.value,
        userKeyword: userKeyword.value || undefined,
      });
    } else {
      res = await examRecordApi.pageExamRecords({
        current: current.value,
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
      return h('span', { class: 'text-xs text-muted-foreground italic' }, '（无输入）');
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
  REVOKED: 'default',
};

const STATUS_LABEL_MAP: Record<string, string> = {
  GRADED: '已评分',
  SUBMITTED: '已提交',
  IN_PROGRESS: '进行中',
  REVOKED: '已撤回',
};

function statusType(status?: string) {
  return STATUS_TYPE_MAP[status ?? ''] ?? 'default';
}

function statusLabel(status?: string) {
  return STATUS_LABEL_MAP[status ?? ''] ?? status ?? '—';
}

const aiDeductions = computed(() => parseAiScoreDetail()?.deductions ?? []);

// ===================== V16 教师批阅（EXR-04 升级：改分 → 批阅） =====================
const reviewVisible = ref(false);
const reviewRecord = ref<ExamRecordDTO | null>(null);

function openReview(record: ExamRecordDTO) {
  reviewRecord.value = record;
  reviewVisible.value = true;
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
        : h('span', { class: 'text-muted-foreground' }, '—'),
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
      if (shown == null) return h('span', { class: 'text-muted-foreground' }, '—');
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
        return h('span', { class: 'text-muted-foreground' }, '—');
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
        : h('span', { class: 'text-muted-foreground' }, '—'),
  },
  {
    title: '操作',
    key: 'action',
    width: 320,
    fixed: 'right' as const,
    render: (row: ExamRecordDTO) =>
      h('div', { class: 'flex items-center gap-1' }, [
        h(
          NTooltip,
          { trigger: 'hover' },
          {
            trigger: () =>
              row.workspaceId && row.snapshotId
                ? withAccess(
                    h(
                      NButton,
                      {
                        quaternary: true,
                        circle: true,
                        size: 'small',
                        type: 'info',
                        onClick: () => openSubmittedCode(row),
                      },
                      () => h(NIcon, null, () => h(CodeIcon)),
                    ),
                    'exam:record:list',
                  )
                : null,
            default: () => '查看提交代码',
          },
        ),
        h(
          NTooltip,
          { trigger: 'hover' },
          {
            trigger: () =>
              withAccess(
                h(
                  NButton,
                  {
                    quaternary: true,
                    circle: true,
                    size: 'small',
                    onClick: () => openDetail(row),
                  },
                  () => h(NIcon, null, () => h(EyeIcon)),
                ),
                'exam:record:list',
              ),
            default: () => '查看详情',
          },
        ),
        h(
          NTooltip,
          { trigger: 'hover' },
          {
            trigger: () =>
              withAccess(
                h(
                  NButton,
                  {
                    quaternary: true,
                    circle: true,
                    size: 'small',
                    type: 'primary',
                    onClick: () => openReview(row),
                  },
                  () => h(NIcon, null, () => h(EditIcon)),
                ),
                'exam:record:adjust',
              ),
            default: () => '批阅',
          },
        ),
        h(
          NTooltip,
          { trigger: 'hover' },
          {
            trigger: () =>
              withAccess(
                h(
                  NButton,
                  {
                    quaternary: true,
                    circle: true,
                    size: 'small',
                    onClick: () => openHistory(row),
                  },
                  () => h(NIcon, null, () => h(ListIcon)),
                ),
                'exam:record:adjust',
              ),
            default: () => '修改历史',
          },
        ),
        h(
          NTooltip,
          { trigger: 'hover' },
          {
            trigger: () =>
              withAccess(
                h(
                  NButton,
                  {
                    quaternary: true,
                    circle: true,
                    size: 'small',
                    type: 'info',
                    onClick: () => handleRegrade(row),
                  },
                  () => h(NIcon, null, () => h(RobotIcon)),
                ),
                'exam:grade',
              ),
            default: () => '重跑自动评分',
          },
        ),
        isOwnPractice(row) && (row.status === 'SUBMITTED' || row.status === 'GRADED')
          ? h(
              NTooltip,
              { trigger: 'hover' },
              {
                trigger: () =>
                  withAccess(
                    h(
                      NButton,
                      {
                        quaternary: true,
                        circle: true,
                        size: 'small',
                        type: 'warning',
                        onClick: () => handleRevoke(row),
                      },
                      () => h(NIcon, null, () => h(UnlinkIcon)),
                    ),
                    'exam:practice',
                  ),
                default: () => '撤回',
              },
            )
          : null,
        isOwnPractice(row)
          ? h(
              NTooltip,
              { trigger: 'hover' },
              {
                trigger: () =>
                  withAccess(
                    h(
                      NButton,
                      {
                        quaternary: true,
                        circle: true,
                        size: 'small',
                        type: 'error',
                        onClick: () => handleDelete(row),
                      },
                      () => h(NIcon, null, () => h(DeleteIcon)),
                    ),
                    'exam:practice',
                  ),
                default: () => '删除',
              },
            )
          : null,
      ]),
  },
];

// 初始化（教师筛选下拉数据按需加载；?questionId= 下钻）
if (routeQuestionId > 0) {
  filterQuestionId.value = routeQuestionId;
}
if (canAdjustRecords.value) {
  loadTeacherFilterOptions();
}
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
      <span v-if="routeQuestionId > 0" class="text-xs text-muted-foreground">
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
      @update:page="(p: number) => handlePageChange(p, pageSize)"
      @update:page-size="(s: number) => handlePageChange(1, s)"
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
              <span v-else class="text-muted-foreground">未进行 AI 评分</span>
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
                <div class="text-xs text-muted-foreground">
                  AI 得分 / {{ parseAiScoreDetail()?.maxScore }}
                </div>
              </div>
              <div class="flex-1">
                <p class="text-sm leading-relaxed text-foreground">
                  {{ parseAiScoreDetail()?.comment }}
                </p>
              </div>
            </div>

            <!-- AI 扣分项 -->
            <template v-if="aiDeductions.length > 0">
              <h4 class="mb-2 text-xs font-medium text-muted-foreground">AI 扣分项</h4>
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

    <!-- V16 批阅弹窗（EXR-04 升级：截图 + 输入输出回放 + 评语批阅） -->
    <ReviewModal
      v-model:visible="reviewVisible"
      :record="reviewRecord"
      @success="loadData"
    />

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
                <div v-if="log.comment" class="text-xs text-muted-foreground">{{ log.comment }}</div>
              </div>
              <div class="text-right text-xs text-muted-foreground">
                <div>{{ log.operatorName || '未知操作人' }}</div>
                <div>{{ dayjs(log.createdAt).format('YYYY-MM-DD HH:mm:ss') }}</div>
              </div>
            </div>
          </n-list-item>
        </n-list>
        <n-empty v-else description="暂无改分记录" />
      </n-spin>
    </n-modal>

    <!-- 提交代码回看：多文件目录 + 只读代码 + HTML 预览 -->
    <n-modal
      v-model:show="codeVisible"
      preset="card"
      :title="`提交代码 · ${codeRecord?.userRealName || codeRecord?.username || ''}（${codeRecord?.questionName || codeRecord?.questionTitle || '练习'}）`"
      :style="{ width: 'min(1400px, 96vw)' }"
    >
      <n-alert
        v-if="codeRecord && !codeRecord.snapshotId"
        type="warning"
        :show-icon="false"
        class="mb-2"
      >
        该练习尚未提交，下方展示的是练习工作区的当前代码；学生提交后这里显示提交快照。
      </n-alert>
      <PracticeCodeViewer
        v-if="codeRecord"
        :record-id="codeRecord.id"
        height="64vh"
        empty-description="该练习工作区暂无代码文件"
      />
      <template #action>
        <div class="flex w-full items-center justify-between gap-3">
          <div class="text-xs text-muted-foreground">
            未提交时展示练习工作区当前代码，提交后展示提交快照；如需在编辑器中查看，可在编程工作台打开。
          </div>
          <div class="flex shrink-0 gap-2">
            <n-button
              v-if="codeRecord?.workspaceId"
              quaternary
              @click="openWorkspaceReview(codeRecord)"
            >
              在编程工作台打开
            </n-button>
            <n-button type="primary" @click="codeVisible = false">关闭</n-button>
          </div>
        </div>
      </template>
    </n-modal>
  </div>
</template>
