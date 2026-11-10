<script setup lang="ts">
defineOptions({ name: 'ExamManage' });
import { computed, h, reactive, ref, resolveDirective, withDirectives } from 'vue';
import type { DataTableColumns, FormInst } from 'naive-ui';
import { NButton, NIcon, NInputNumber, NSpace, NTag, NTooltip } from 'naive-ui';
import { useMessage, useDialog } from 'naive-ui';
import dayjs from 'dayjs';
import {
  AddIcon,
  DeleteIcon,
  EditIcon,
  ExportIcon,
  EyeIcon,
  ListIcon,
  RocketIcon,
  SearchIcon,
  SettingIcon,
  TrophyIcon,
  UnlinkIcon,
} from '../icons';
import { exportTable } from '#/utils/export';
import {
  examApi,
  type ExamDTO,
  type ExamQuestionRefItemRequest,
  type ExamQuestionRefDTO,
  type ExamResultVO,
  type ExamStatus,
} from '#/api/shellforge/exam';
import { examQuestionApi, type ExamQuestionDTO } from '#/api/shellforge/exam-question';
import { listOrganizations, type OrganizationDTO } from '#/api/system/organization';
import { hostApi, type HostDTO } from '#/api/shellforge/host';
import ReviewDrawer from './review-drawer.vue';

const message = useMessage();
const dialog = useDialog();
const accessDirective = resolveDirective('access');

// ===================== 考试列表 =====================
const loading = ref(false);
const dataSource = ref<ExamDTO[]>([]);
const total = ref(0);
const current = ref(1);
const pageSize = ref(20);
const keyword = ref('');
const filterStatus = ref<string | undefined>(undefined);

const statusOptions = [
  { label: '草稿', value: 'DRAFT' },
  { label: '已发布', value: 'PUBLISHED' },
  { label: '已撤回', value: 'WITHDRAWN' },
];

const STATUS_TYPE_MAP: Record<string, 'default' | 'success' | 'warning' | 'info'> = {
  DRAFT: 'default',
  PUBLISHED: 'success',
  WITHDRAWN: 'warning',
};
const STATUS_LABEL_MAP: Record<string, string> = {
  DRAFT: '草稿',
  PUBLISHED: '已发布',
  WITHDRAWN: '已撤回',
};

function statusType(status?: string) {
  return STATUS_TYPE_MAP[status ?? ''] ?? 'default';
}
function statusLabel(status?: string) {
  return STATUS_LABEL_MAP[status ?? ''] ?? status ?? '—';
}

async function loadData() {
  loading.value = true;
  try {
    const res: any = await examApi.pageExams({
      keyword: keyword.value || undefined,
      status: filterStatus.value,
      page: current.value,
      size: pageSize.value,
    });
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
  prefix: ({ itemCount }: { itemCount: number }) => `共 ${itemCount} 场考试`,
}));

// ===================== 新增/编辑基本信息 =====================
const formVisible = ref(false);
const editingId = ref<number | null>(null);
const submitting = ref(false);
const formRef = ref<FormInst | null>(null);

interface ExamFormState {
  name: string;
  description: string;
  timeRange: [number, number] | null;
  durationMin: number;
}

const formState = reactive<ExamFormState>({
  name: '',
  description: '',
  timeRange: null,
  durationMin: 60,
});

function resetForm() {
  Object.assign(formState, {
    name: '',
    description: '',
    timeRange: null,
    durationMin: 60,
  });
  formRef.value?.restoreValidation();
}

function openCreate() {
  editingId.value = null;
  resetForm();
  formVisible.value = true;
}

function openEdit(record: ExamDTO) {
  editingId.value = record.id;
  Object.assign(formState, {
    name: record.name,
    description: record.description ?? '',
    timeRange: [
      dayjs(record.startTime).valueOf(),
      dayjs(record.endTime).valueOf(),
    ] as [number, number],
    durationMin: record.durationMin,
  });
  formVisible.value = true;
}

async function handleSubmit() {
  try {
    await formRef.value?.validate();
  } catch {
    return false;
  }
  if (!formState.timeRange) {
    message.warning('请选择考试时间窗口');
    return false;
  }
  submitting.value = true;
  try {
    const payload = {
      name: formState.name,
      description: formState.description || undefined,
      startTime: dayjs(formState.timeRange[0]).format('YYYY-MM-DD HH:mm:ss'),
      endTime: dayjs(formState.timeRange[1]).format('YYYY-MM-DD HH:mm:ss'),
      durationMin: formState.durationMin,
    };
    if (editingId.value != null) {
      await examApi.updateExam(editingId.value, payload);
      message.success('已更新');
    } else {
      await examApi.createExam(payload);
      message.success('已创建，请继续组卷并发布');
    }
    formVisible.value = false;
    loadData();
  } catch {
    // 拦截器统一处理
  } finally {
    submitting.value = false;
  }
  return false;
}

// ===================== 删除 / 撤回 =====================
function handleDelete(record: ExamDTO) {
  dialog.warning({
    title: '确认删除',
    content: `确定要删除试卷「${record.name}」吗？仅草稿可删除。`,
    positiveText: '删除',
    negativeText: '取消',
    async onPositiveClick() {
      await examApi.deleteExam(record.id);
      message.success('已删除');
      loadData();
    },
  });
}

async function handleWithdraw(record: ExamDTO) {
  try {
    await examApi.withdrawExam(record.id);
    message.success('已撤回');
    loadData();
  } catch {
    // 拦截器统一处理
  }
}

// ===================== 组卷弹窗 =====================
const questionsVisible = ref(false);
const questionsExam = ref<ExamDTO | null>(null);
const questionsSaving = ref(false);
const questionPool = ref<ExamQuestionDTO[]>([]);
const questionPoolLoading = ref(false);
const poolKeyword = ref('');
const poolQuestionType = ref<string | undefined>(undefined);
const checkedQuestionIds = ref<number[]>([]);
const scoreMap = ref<Record<number, number>>({});

const questionTypeOptions = [
  { label: '上机操作题', value: 'HANDS_ON' },
  { label: '客观题', value: 'OBJECTIVE' },
];

const poolColumns: DataTableColumns<ExamQuestionDTO> = [
  { type: 'selection' as const },
  { title: '题目名称', key: 'name', width: 160, ellipsis: { tooltip: true } },
  { title: '题目要求', key: 'title', ellipsis: { tooltip: true }, minWidth: 200 },
  { title: '类型', key: 'questionType', width: 90, align: 'center',
    render: (row) => h(NTag, { size: 'small', type: row.questionType === 'OBJECTIVE' ? 'info' : 'default' },
      () => (row.questionType === 'OBJECTIVE' ? '客观题' : '上机题')) },
  { title: '默认分值', key: 'score', width: 80, align: 'center' },
];

const selectedRefColumns: DataTableColumns<ExamQuestionRefDTO> = [
  { title: '题号', key: 'sortNo', width: 60, align: 'center',
    render: (_row, index) => index + 1 },
  { title: '题目名称', key: 'questionName', width: 160, ellipsis: { tooltip: true } },
  { title: '题目要求', key: 'questionTitle', ellipsis: { tooltip: true }, minWidth: 180 },
  { title: '类型', key: 'questionType', width: 80, align: 'center',
    render: (row) => h(NTag, { size: 'small', type: row.questionType === 'OBJECTIVE' ? 'info' : 'default' },
      () => (row.questionType === 'OBJECTIVE' ? '客观题' : '上机题')) },
  { title: '分值', key: 'score', width: 150, align: 'center',
    render: (row) => h(NInputNumber, {
      value: row.score,
      size: 'small',
      min: 1,
      max: 100,
      style: 'width: 120px',
      'onUpdate:value': (v: number | null) => { row.score = v ?? 1; },
    }) },
];

const selectedRefs = computed<ExamQuestionRefDTO[]>(() => {
  if (!questionsExam.value) return [];
  const byId = new Map<number, ExamQuestionRefDTO>();
  (questionsExam.value.questionRefs ?? []).forEach((r) => byId.set(r.questionId, { ...r }));
  checkedQuestionIds.value.forEach((qid) => {
    if (!byId.has(qid)) {
      const q = questionPool.value.find((x) => x.id === qid);
      byId.set(qid, {
        id: 0,
        examId: questionsExam.value?.id ?? 0,
        questionId: qid,
        sortNo: 0,
        score: scoreMap.value[qid] ?? q?.score ?? 1,
        questionName: q?.name,
        questionTitle: q?.title,
        questionType: q?.questionType ?? 'HANDS_ON',
      });
    }
  });
  return [...byId.values()];
});

const selectedTotalScore = computed(() =>
  selectedRefs.value.reduce((sum, r) => sum + (r.score ?? 0), 0),
);

async function openQuestions(record: ExamDTO) {
  questionsExam.value = record;
  checkedQuestionIds.value = (record.questionRefs ?? []).map((r) => r.questionId);
  await loadQuestionPool();
  questionsVisible.value = true;
}

async function loadQuestionPool() {
  questionPoolLoading.value = true;
  try {
    const res: any = await examQuestionApi.listExamQuestions({
      keyword: poolKeyword.value || undefined,
      questionType: poolQuestionType.value as any,
      page: 1,
      size: 200,
    });
    questionPool.value = res?.records ?? [];
  } catch {
    // 拦截器统一处理
  } finally {
    questionPoolLoading.value = false;
  }
}

async function handleSaveQuestions() {
  if (!questionsExam.value) return;
  const items: ExamQuestionRefItemRequest[] = selectedRefs.value.map((r, idx) => ({
    questionId: r.questionId,
    sortNo: idx + 1,
    score: r.score ?? 1,
  }));
  if (items.length === 0) {
    message.warning('请至少选择一道题目');
    return;
  }
  questionsSaving.value = true;
  try {
    const updated = await examApi.saveExamQuestions(questionsExam.value.id, items);
    questionsExam.value = updated;
    message.success(`已保存 ${items.length} 道题，总分 ${updated.totalScore}`);
    loadData();
    questionsVisible.value = false;
  } catch {
    // 拦截器统一处理
  } finally {
    questionsSaving.value = false;
  }
}

// ===================== 发布弹窗 =====================
const publishVisible = ref(false);
const publishExam = ref<ExamDTO | null>(null);
const publishSaving = ref(false);
const orgs = ref<OrganizationDTO[]>([]);
const hosts = ref<HostDTO[]>([]);
const selectedOrgIds = ref<number[]>([]);
const selectedHostIds = ref<number[]>([]);

const orgOptions = computed(() => orgs.value.map((o) => ({ label: o.name, value: o.id })));
const hostOptions = computed(() =>
  hosts.value
    .filter((hst) => hst.enabled)
    .map((hst) => ({ label: `${hst.name ?? hst.ip}（${hst.ip}）`, value: hst.id })),
);

async function openPublish(record: ExamDTO) {
  publishExam.value = record;
  selectedOrgIds.value = record.orgIds ?? [];
  selectedHostIds.value = record.hostIds ?? [];
  if (orgs.value.length === 0) {
    try {
      orgs.value = (await listOrganizations()) ?? [];
    } catch {
      // 拦截器统一处理
    }
  }
  if (hosts.value.length === 0) {
    try {
      hosts.value = (await hostApi.listHosts()) ?? [];
    } catch {
      // 拦截器统一处理
    }
  }
  publishVisible.value = true;
}

async function handlePublish() {
  if (!publishExam.value) return;
  if (selectedOrgIds.value.length === 0) {
    message.warning('请至少选择一个发布组织');
    return;
  }
  publishSaving.value = true;
  try {
    await examApi.publishExam(publishExam.value.id, {
      orgIds: selectedOrgIds.value,
      hostIds: selectedHostIds.value.length > 0 ? selectedHostIds.value : undefined,
    });
    message.success(
      selectedHostIds.value.length > 0
        ? '发布成功（已限定考试主机范围）'
        : '发布成功（未限定主机：学生自选并留痕）',
    );
    publishVisible.value = false;
    loadData();
  } catch {
    // 拦截器统一处理
  } finally {
    publishSaving.value = false;
  }
}

// ===================== 成绩抽屉 =====================
const resultsVisible = ref(false);
const resultsExam = ref<ExamDTO | null>(null);
const resultsLoading = ref(false);
const results = ref<ExamResultVO[]>([]);
const reviewDrawerVisible = ref(false);
const reviewResult = ref<ExamResultVO | null>(null);

const resultColumns: DataTableColumns<ExamResultVO> = [
  { title: '学号', key: 'username', width: 120 },
  { title: '姓名', key: 'realName', width: 100, render: (row) => row.realName ?? '—' },
  { title: '组织', key: 'orgName', width: 120, ellipsis: true, render: (row) => row.orgName ?? '—' },
  { title: '总分', key: 'totalScore', width: 70, align: 'center',
    render: (row) => (row.totalScore != null ? String(row.totalScore) : '—') },
  { title: '用时', key: 'durationSec', width: 90, align: 'center',
    render: (row) =>
      row.durationSec != null
        ? `${Math.floor(row.durationSec / 60)}分${row.durationSec % 60}秒`
        : '—' },
  { title: '交卷状态', key: 'sessionStatus', width: 90, align: 'center',
    render: (row) => {
      const map: Record<string, string> = {
        ENTERED: '进行中',
        SUBMITTED: '已交卷',
        AUTO_SUBMITTED: '超时交卷',
      };
      return h(NTag, { size: 'small', type: row.sessionStatus === 'ENTERED' ? 'warning' : 'info' },
        () => map[row.sessionStatus ?? ''] ?? '—');
    } },
  { title: '批阅状态', key: 'reviewStatus', width: 90, align: 'center',
    render: (row) =>
      h(NTag, { size: 'small', type: row.reviewStatus === 'DONE' ? 'success' : 'warning' },
        () => (row.reviewStatus === 'DONE' ? '已批阅' : '待批阅')) },
  { title: '操作', key: 'action', width: 90, align: 'center',
    render: (row) =>
      withDirectives(
        h(NButton,
          { text: true, type: 'primary', size: 'small',
            disabled: row.sessionStatus === 'ENTERED',
            onClick: () => openReview(row) },
          () => '批阅'),
        [[accessDirective!, 'exam:paper:review']],
      ) },
];

async function openResults(record: ExamDTO) {
  resultsExam.value = record;
  resultsVisible.value = true;
  await loadResults();
}

async function loadResults() {
  if (!resultsExam.value) return;
  resultsLoading.value = true;
  try {
    results.value = (await examApi.getExamResults(resultsExam.value.id)) ?? [];
  } catch {
    // 拦截器统一处理
  } finally {
    resultsLoading.value = false;
  }
}

function openReview(row: ExamResultVO) {
  reviewResult.value = row;
  reviewDrawerVisible.value = true;
}

/** EXM-10 成绩导出：复用前端 exportTable 基础设施 */
async function handleExportResults() {
  if (!resultsExam.value) return;
  try {
    exportTable<ExamResultVO>({
      filename: `考试成绩_${resultsExam.value.name}_${dayjs().format('YYYYMMDD')}`,
      columns: [
        { title: '学号', dataIndex: 'username' },
        { title: '姓名', dataIndex: 'realName' },
        { title: '组织', dataIndex: 'orgName' },
        { title: '总分', dataIndex: 'totalScore' },
        {
          title: '用时(秒)',
          dataIndex: 'durationSec',
        },
        {
          title: '批阅状态',
          dataIndex: 'reviewStatus',
          formatter: (v) => (v === 'DONE' ? '已批阅' : '待批阅'),
        },
      ],
      data: results.value,
    });
    message.success('已导出');
  } catch {
    // 拦截器统一处理
  }
}

// ===================== 详情抽屉 =====================
const detailVisible = ref(false);
const detailExam = ref<ExamDTO | null>(null);

function openDetail(record: ExamDTO) {
  detailExam.value = record;
  detailVisible.value = true;
}

function formatDT(v?: string) {
  return v ? dayjs(v).format('YYYY-MM-DD HH:mm:ss') : '—';
}

// ===================== 表格列 =====================
const columns: DataTableColumns<ExamDTO> = [
  { title: '考试名称', key: 'name', width: 180, ellipsis: { tooltip: true } },
  {
    title: '时间窗口',
    key: 'startTime',
    width: 300,
    render: (row) => `${formatDT(row.startTime)} ~ ${formatDT(row.endTime)}`,
  },
  { title: '时长(分)', key: 'durationMin', width: 80, align: 'center' },
  { title: '总分', key: 'totalScore', width: 70, align: 'center' },
  { title: '发布组织', key: 'orgNames', minWidth: 140, ellipsis: true,
    render: (row) => (row.orgNames ?? []).join('、') || '—' },
  {
    title: '状态',
    key: 'status',
    width: 90,
    align: 'center',
    render: (row) => h(NTag, { type: statusType(row.status), size: 'small' }, () => statusLabel(row.status)),
  },
  {
    title: '操作',
    key: 'action',
    width: 260,
    fixed: 'right',
    render: (row) =>
      h(NSpace, { size: 4, wrap: false }, () => [
        withDirectives(
          h(NTooltip, { trigger: 'hover' }, {
            trigger: () => h(NButton, { text: true, size: 'small', onClick: () => openDetail(row) },
              () => h(NIcon, null, () => h(EyeIcon))),
            default: () => '详情',
          }),
          [[accessDirective!, 'exam:paper:list']],
        ),
        withDirectives(
          h(NTooltip, { trigger: 'hover' }, {
            trigger: () => h(NButton, { text: true, type: 'primary', size: 'small', onClick: () => openEdit(row) },
              () => h(NIcon, null, () => h(EditIcon))),
            default: () => '编辑',
          }),
          [[accessDirective!, 'exam:paper:manage']],
        ),
        withDirectives(
          h(NTooltip, { trigger: 'hover' }, {
            trigger: () => h(NButton, { text: true, type: 'primary', size: 'small', onClick: () => openQuestions(row) },
              () => h(NIcon, null, () => h(ListIcon))),
            default: () => '组卷',
          }),
          [[accessDirective!, 'exam:paper:manage']],
        ),
        withDirectives(
          h(NTooltip, { trigger: 'hover' }, {
            trigger: () =>
              h(NButton,
                { text: true, type: row.status === 'PUBLISHED' ? 'warning' : 'success', size: 'small',
                  onClick: () => (row.status === 'PUBLISHED' ? handleWithdraw(row) : openPublish(row)) },
                () => h(NIcon, null, () => h(row.status === 'PUBLISHED' ? UnlinkIcon : RocketIcon))),
            default: () => (row.status === 'PUBLISHED' ? '撤回' : '发布'),
          }),
          [[accessDirective!, 'exam:paper:manage']],
        ),
        withDirectives(
          h(NTooltip, { trigger: 'hover' }, {
            trigger: () => h(NButton, { text: true, type: 'success', size: 'small', onClick: () => openResults(row) },
              () => h(NIcon, null, () => h(TrophyIcon))),
            default: () => '成绩',
          }),
          [[accessDirective!, 'exam:paper:list']],
        ),
        withDirectives(
          h(NTooltip, { trigger: 'hover' }, {
            trigger: () => h(NButton, { text: true, type: 'error', size: 'small', onClick: () => handleDelete(row) },
              () => h(NIcon, null, () => h(DeleteIcon))),
            default: () => '删除',
          }),
          [[accessDirective!, 'exam:paper:manage']],
        ),
      ]),
  },
];

// 初始化
loadData();
</script>

<template>
  <div class="p-4">
    <div class="mb-4 flex flex-wrap items-center gap-3">
      <h2 class="text-lg font-medium">考试管理</h2>
      <div class="ml-auto flex items-center gap-3">
        <n-input
          v-model:value="keyword"
          placeholder="按考试名称搜索"
          clearable
          style="width: 220px"
          @keydown.enter="handleSearch"
        >
          <template #prefix><n-icon><SearchIcon /></n-icon></template>
        </n-input>
        <n-select
          v-model:value="filterStatus"
          :options="statusOptions"
          placeholder="状态"
          clearable
          style="width: 120px"
        />
        <n-button @click="handleSearch">
          <template #icon><n-icon><SearchIcon /></n-icon></template>
          搜索
        </n-button>
        <n-button v-access="'exam:paper:manage'" type="primary" @click="openCreate">
          <template #icon><n-icon><AddIcon /></n-icon></template>
          新增试卷
        </n-button>
      </div>
    </div>

    <n-data-table
      :columns="columns"
      :data="dataSource"
      :loading="loading"
      :row-key="(row: ExamDTO) => row.id"
      :scroll-x="1200"
      remote
      :pagination="pagination"
      @update:page="(p) => handlePageChange(p, pageSize)"
      @update:page-size="(s) => handlePageChange(1, s)"
    />

    <!-- 新增/编辑基本信息 -->
    <n-modal
      v-model:show="formVisible"
      :title="editingId != null ? '编辑考试' : '新增考试（试卷）'"
      preset="dialog"
      positive-text="确定"
      negative-text="取消"
      :positive-button-props="{ loading: submitting, type: 'primary' }"
      :style="{ width: '560px' }"
      :mask-closable="false"
      @positive-click="handleSubmit"
      @negative-click="() => (formVisible = false)"
    >
      <n-form ref="formRef" :model="formState" label-placement="top">
        <n-form-item label="考试名称" path="name" :rule="{ required: true, message: '请输入考试名称' }">
          <n-input v-model:value="formState.name" placeholder="请输入考试名称" :maxlength="128" />
        </n-form-item>
        <n-form-item label="考试说明" path="description">
          <n-input
            v-model:value="formState.description"
            type="textarea"
            :autosize="{ minRows: 2, maxRows: 5 }"
            placeholder="考试说明（可选）"
          />
        </n-form-item>
        <n-form-item label="考试时间窗口" path="timeRange" :rule="{ required: true, message: '请选择时间窗口' }">
          <div class="w-full">
            <n-date-picker v-model:value="formState.timeRange" type="datetimerange" clearable style="width: 100%" />
          </div>
        </n-form-item>
        <n-form-item label="考试时长（分钟）" path="durationMin" :rule="{ required: true, message: '请输入时长' }">
          <div class="w-full">
            <n-input-number v-model:value="formState.durationMin" :min="1" :max="600" style="width: 100%" />
            <div class="mt-1 text-xs text-gray-500">
              学生实际作答时长 = min(时长, 结束时间 - 进入时间)，进入考试后一次定死
            </div>
          </div>
        </n-form-item>
      </n-form>
    </n-modal>

    <!-- 组卷弹窗 -->
    <n-modal
      v-model:show="questionsVisible"
      :title="`组卷：${questionsExam?.name ?? ''}`"
      preset="card"
      :style="{ width: '900px' }"
      :mask-closable="false"
    >
      <div class="mb-3 flex flex-wrap items-center gap-3">
        <n-input
          v-model:value="poolKeyword"
          placeholder="题目关键字"
          clearable
          style="width: 200px"
          @keydown.enter="loadQuestionPool"
        />
        <n-select
          v-model:value="poolQuestionType"
          :options="questionTypeOptions"
          placeholder="题目类型"
          clearable
          style="width: 140px"
          @update:value="loadQuestionPool"
        />
        <n-button size="small" @click="loadQuestionPool">查询题库</n-button>
        <span class="ml-auto text-sm">
          已选 <b>{{ selectedRefs.length }}</b> 题，总分
          <b class="text-green-600">{{ selectedTotalScore }}</b>
        </span>
      </div>
      <n-data-table
        :columns="poolColumns"
        :data="questionPool"
        :loading="questionPoolLoading"
        :row-key="(row: ExamQuestionDTO) => row.id"
        :pagination="false"
        size="small"
        :max-height="240"
        v-model:checked-row-keys="checkedQuestionIds"
      />
      <h4 class="mb-2 mt-4 text-sm font-medium">卷面题目（可设置分值）</h4>
      <n-data-table
        :columns="selectedRefColumns"
        :data="selectedRefs"
        :row-key="(row: ExamQuestionRefDTO) => row.questionId"
        :pagination="false"
        size="small"
        :max-height="200"
      />
      <template #footer>
        <div class="flex justify-end gap-3">
          <n-button @click="questionsVisible = false">取消</n-button>
          <n-button type="primary" :loading="questionsSaving" @click="handleSaveQuestions">
            <template #icon><n-icon><SettingIcon /></n-icon></template>
            保存试卷题目
          </n-button>
        </div>
      </template>
    </n-modal>

    <!-- 发布弹窗 -->
    <n-modal
      v-model:show="publishVisible"
      :title="`发布考试：${publishExam?.name ?? ''}`"
      preset="dialog"
      positive-text="发布"
      negative-text="取消"
      :positive-button-props="{ loading: publishSaving, type: 'primary' }"
      :style="{ width: '560px' }"
      :mask-closable="false"
      @positive-click="handlePublish"
      @negative-click="() => (publishVisible = false)"
    >
      <n-form label-placement="top">
        <n-form-item label="发布组织（多选）">
          <div class="w-full">
            <n-select
              v-model:value="selectedOrgIds"
              :options="orgOptions"
              multiple
              filterable
              placeholder="选择发布到的组织（可多选）"
              style="width: 100%"
            />
            <div class="mt-1 text-xs text-gray-500">仅所选组织的学生可见该考试</div>
          </div>
        </n-form-item>
        <n-form-item label="考试可用主机（可空 = 学生自选并留痕）">
          <div class="w-full">
            <n-select
              v-model:value="selectedHostIds"
              :options="hostOptions"
              multiple
              filterable
              placeholder="不选 = 学生自选任意主机（与练习一致，留痕）"
              style="width: 100%"
            />
            <div class="mt-1 text-xs text-gray-500">
              选定后：考试期间学生只能连接这些主机（交卷后自动收回）；不选则不限制
            </div>
          </div>
        </n-form-item>
      </n-form>
    </n-modal>

    <!-- 成绩抽屉 -->
    <n-drawer v-model:show="resultsVisible" :width="900" placement="right">
      <n-drawer-content :title="`成绩：${resultsExam?.name ?? ''}`" :native-scrollbar="true">
        <div class="mb-3 flex justify-end">
          <n-button v-access="'exam:paper:export'" size="small" @click="handleExportResults">
            <template #icon><n-icon><ExportIcon /></n-icon></template>
            导出成绩
          </n-button>
        </div>
        <n-data-table
          :columns="resultColumns"
          :data="results"
          :loading="resultsLoading"
          :row-key="(row: ExamResultVO) => row.sessionId"
          :pagination="false"
          size="small"
          :max-height="560"
        />
      </n-drawer-content>
    </n-drawer>

    <!-- 详情抽屉 -->
    <n-drawer v-model:show="detailVisible" :width="620" placement="right">
      <n-drawer-content title="考试详情" :native-scrollbar="true">
        <template v-if="detailExam">
          <n-descriptions :column="1" bordered size="small" class="mb-4">
            <n-descriptions-item label="考试名称">{{ detailExam.name }}</n-descriptions-item>
            <n-descriptions-item label="考试说明">
              {{ detailExam.description || '—' }}
            </n-descriptions-item>
            <n-descriptions-item label="时间窗口">
              {{ formatDT(detailExam.startTime) }} ~ {{ formatDT(detailExam.endTime) }}
            </n-descriptions-item>
            <n-descriptions-item label="时长">{{ detailExam.durationMin }} 分钟</n-descriptions-item>
            <n-descriptions-item label="总分">{{ detailExam.totalScore }}</n-descriptions-item>
            <n-descriptions-item label="状态">
              <n-tag :type="statusType(detailExam.status)" size="small">
                {{ statusLabel(detailExam.status) }}
              </n-tag>
            </n-descriptions-item>
            <n-descriptions-item label="发布组织">
              {{ (detailExam.orgNames ?? []).join('、') || '未发布' }}
            </n-descriptions-item>
            <n-descriptions-item label="主机范围">
              {{
                (detailExam.hostIds ?? []).length > 0
                  ? `${detailExam.hostIds?.length} 台限定主机`
                  : '不限定（学生自选 + 留痕）'
              }}
            </n-descriptions-item>
            <n-descriptions-item label="创建人">
              {{ detailExam.createdByName || '—' }}
            </n-descriptions-item>
          </n-descriptions>

          <h4 class="mb-2 text-sm font-medium">
            试卷题目（{{ (detailExam.questionRefs ?? []).length }} 题）
          </h4>
          <n-list size="small">
            <n-list-item v-for="(refItem, i) in detailExam.questionRefs ?? []" :key="refItem.id ?? i">
              <div class="flex w-full items-center justify-between gap-3">
                <div class="flex-1 overflow-hidden">
                  <div class="flex items-center gap-2">
                    <span class="text-xs text-gray-400">#{{ i + 1 }}</span>
                    <n-tag :type="refItem.questionType === 'OBJECTIVE' ? 'info' : 'default'" size="small">
                      {{ refItem.questionType === 'OBJECTIVE' ? '客观题' : '上机题' }}
                    </n-tag>
                    <span class="truncate">{{ refItem.questionName || '—' }}</span>
                  </div>
                </div>
                <span class="shrink-0 font-medium">{{ refItem.score }} 分</span>
              </div>
            </n-list-item>
          </n-list>
          <n-empty
            v-if="(detailExam.questionRefs ?? []).length === 0"
            description="尚未选题，请点击「组卷」"
            class="mt-2"
          />
        </template>
      </n-drawer-content>
    </n-drawer>

    <!-- 批阅抽屉 -->
    <ReviewDrawer
      v-model:show="reviewDrawerVisible"
      :result="reviewResult"
      @saved="loadResults"
    />
  </div>
</template>
