<script setup lang="ts">
defineOptions({ name: 'ExamQuestions' });
import { computed, h, reactive, ref, resolveDirective, withDirectives } from 'vue';
import type { DataTableColumns, FormInst } from 'naive-ui';
import { NButton, NIcon, NSpace, NSwitch, NTag, NTooltip } from 'naive-ui';
import { useMessage, useDialog } from 'naive-ui';
import {
  AddIcon,
  CheckCircleIcon,
  DeleteIcon,
  EditIcon,
  ExportIcon,
  EyeIcon,
  GridIcon,
  ListIcon,
  PictureIcon,
  SearchIcon,
  StopIcon,
} from '../icons';
import { exportTable } from '#/utils/export';
import PageHeader from '../components/PageHeader.vue';
import { requestClient } from '#/api/request';
import { IMAGE_UPLOAD_TYPE_HINT, SUPPORTED_IMAGE_ACCEPT, isSupportedImageFile } from '#/utils/image-upload';
import { removeImageSegment, splitMarkdownSegments } from '#/utils/markdown-segments';
import { renderMarkdown } from '#/utils/markdown';
import dayjs from 'dayjs';
import {
  examQuestionApi,
  type ExamQuestionDTO,
  type ExamQuestionCreateRequest,
  type ExamQuestionUpdateRequest,
  type ObjectiveContent,
  type ObjectiveOptionInput,
  type QuestionType,
  type VisibleScope,
} from '#/api/codify/exam-question';
import { listOrganizations, type OrganizationDTO } from '#/api/system/organization';
import { listChapters, type ChapterDTO } from '#/api/system/chapter';

const message = useMessage();
const dialog = useDialog();
const accessDirective = resolveDirective('access');

// ===================== 视图切换 =====================
const viewMode = ref<'list' | 'card'>(
  (localStorage.getItem('codify-exam-question-view-mode') as 'list' | 'card') || 'card',
);

function setViewMode(mode: 'list' | 'card') {
  viewMode.value = mode;
  localStorage.setItem('codify-exam-question-view-mode', mode);
}

// ===================== 列表 =====================
const loading = ref(false);
const dataSource = ref<ExamQuestionDTO[]>([]);
const total = ref(0);
const current = ref(1);
const pageSize = ref(20);

// 搜索条件
const keyword = ref('');
const filterDifficulty = ref<string | undefined>(undefined);
const filterIsOnline = ref<boolean | undefined>(undefined);
// V11 新增：题目类型筛选
const filterQuestionType = ref<QuestionType | undefined>(undefined);

const questionTypeOptions: { label: string; value: QuestionType }[] = [
  { label: '上机操作题', value: 'HANDS_ON' },
  { label: '客观题', value: 'OBJECTIVE' },
];

const difficultyOptions: { label: string; value: string }[] = [
  { label: '易', value: 'EASY' },
  { label: '中', value: 'MEDIUM' },
  { label: '难', value: 'HARD' },
];

const onlineOptions = [
  { label: '已上线', value: true },
  { label: '未上线', value: false },
];

const visibleScopeOptions: { label: string; value: VisibleScope }[] = [
  { label: '所有人可见', value: 'PUBLIC' },
  { label: '指定组织可见', value: 'ORGANIZATION' },
  { label: '仅自己可见', value: 'PRIVATE' },
];

// 组织树选择选项
const orgTreeOptions = computed(() =>
  orgs.value.map((o) => ({
    value: o.id,
    label: o.name,
    key: o.id,
  })),
);

async function loadData() {
  loading.value = true;
  try {
    const res: any = await examQuestionApi.listExamQuestions({
      keyword: keyword.value || undefined,
      difficulty: filterDifficulty.value,
      questionType: filterQuestionType.value,
      isOnline: filterIsOnline.value,
      current: current.value,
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

function resetFilters() {
  keyword.value = '';
  filterDifficulty.value = undefined;
  filterIsOnline.value = undefined;
  filterQuestionType.value = undefined;
  current.value = 1;
  loadData();
}

function handlePageChange(page: number, size: number) {
  current.value = page;
  pageSize.value = size;
  loadData();
}

// ===================== 表单弹窗 =====================
const formVisible = ref(false);
const editingId = ref<number | null>(null);
const submitting = ref(false);
const formRef = ref<FormInst | null>(null);

// 组织列表（visibleScope=ORGANIZATION 时选择）
const orgs = ref<OrganizationDTO[]>([]);

// 章节列表（题目关联章节选择）
const chapters = ref<ChapterDTO[]>([]);
const chapterOptions = computed(() =>
  chapters.value.map((c) => ({ label: c.name, value: c.id })),
);

interface FormState extends ExamQuestionCreateRequest {
  id?: number;
  visibleScope?: VisibleScope;
  orgIds?: number[];
  questionType?: QuestionType;
}

const formState = reactive<FormState>({
  title: '',
  name: '',
  referenceAnswer: '',
  questionType: 'HANDS_ON',
  difficulty: 'EASY',
  score: 10,
  suggestedDuration: undefined,
  isOnline: false,
  visibleScope: 'PUBLIC',
  orgIds: [],
  recommendedGroupId: undefined,
  chapterId: undefined,
});

// ===================== V11 客观题编辑（QBK-03） =====================
const objectiveStem = ref('');
const objectiveOptions = ref<ObjectiveOptionInput[]>([]);
const objectiveCorrectKeys = ref<string[]>([]);
const objectiveType = ref<'SINGLE' | 'MULTI' | 'JUDGE'>('SINGLE');

const objectiveTypeOptions = [
  { label: '单选', value: 'SINGLE' },
  { label: '多选', value: 'MULTI' },
  { label: '判断', value: 'JUDGE' },
];

const OPTION_KEYS = ['A', 'B', 'C', 'D', 'E', 'F', 'G', 'H'];

function addObjectiveOption() {
  if (objectiveOptions.value.length >= OPTION_KEYS.length) {
    return;
  }
  objectiveOptions.value.push({
    key: OPTION_KEYS[objectiveOptions.value.length]!,
    text: '',
  });
}

function removeObjectOption(index: number) {
  objectiveOptions.value.splice(index, 1);
  // 重新编排 key
  objectiveOptions.value.forEach((o, i) => {
    o.key = OPTION_KEYS[i]!;
  });
  objectiveCorrectKeys.value = objectiveCorrectKeys.value.filter((k) =>
    objectiveOptions.value.some((o) => o.key === k),
  );
}

function resetObjective() {
  objectiveStem.value = '';
  objectiveOptions.value = [
    { key: 'A', text: '' },
    { key: 'B', text: '' },
    { key: 'C', text: '' },
    { key: 'D', text: '' },
  ];
  objectiveCorrectKeys.value = [];
  objectiveType.value = 'SINGLE';
}

/** 结构化字段 → objectiveContent JSON */
function serializeObjective(): string {
  const content: ObjectiveContent = {
    stem: objectiveStem.value,
    options: objectiveOptions.value.filter((o) => o.text.trim().length > 0),
    correctKeys: [...objectiveCorrectKeys.value],
    objectiveType: objectiveType.value,
  };
  return JSON.stringify(content);
}

/** objectiveContent JSON → 结构化字段 */
function deserializeObjective(json?: string) {
  resetObjective();
  if (!json) return;
  try {
    const parsed = JSON.parse(json) as ObjectiveContent;
    objectiveStem.value = parsed.stem ?? '';
    objectiveType.value = parsed.objectiveType ?? 'SINGLE';
    objectiveCorrectKeys.value = [...(parsed.correctKeys ?? [])];
    if (parsed.options && parsed.options.length > 0) {
      objectiveOptions.value = parsed.options.map((o, i) => ({
        key: o.key || OPTION_KEYS[i]!,
        text: o.text ?? '',
      }));
    }
  } catch {
    // 历史数据异常时保留空白表单
  }
}

function validateObjective(): string | null {
  const filled = objectiveOptions.value.filter((o) => o.text.trim().length > 0);
  if (filled.length < 2) {
    return '客观题至少需要 2 个选项';
  }
  if (objectiveCorrectKeys.value.length === 0) {
    return '请勾选正确答案';
  }
  if (
    objectiveType.value !== 'MULTI'
    && objectiveCorrectKeys.value.length > 1
  ) {
    return '单选/判断题只能勾选一个正确答案';
  }
  return null;
}

// ===================== 图片上传（V8 新增） =====================
const titleTextareaRef = ref<HTMLElement | null>(null);
const uploadLoading = ref(false);

/** 上传图片到服务器，返回 Markdown 图片语法插入到 title 光标位置 */
async function uploadImageToTitle(file: File) {
  if (!isSupportedImageFile(file)) {
    message.warning(IMAGE_UPLOAD_TYPE_HINT);
    return;
  }
  uploadLoading.value = true;
  try {
    const formData = new FormData();
    formData.append('file', file);
    const res: any = await requestClient.post('/upload', formData, {
      headers: { 'Content-Type': 'multipart/form-data' },
    });
    const url = res?.url ?? res?.data?.url;
    if (!url) {
      message.error('上传失败：未获取到图片地址');
      return;
    }
    const mdImg = `![${file.name}](${url})`;
    insertAtCursor(mdImg);
    message.success('图片已插入');
  } catch {
    message.error('图片上传失败');
  } finally {
    uploadLoading.value = false;
  }
}

/** 在 title textarea 光标位置插入文本 */
function insertAtCursor(text: string) {
  const el = titleTextareaRef.value?.querySelector('textarea') as HTMLTextAreaElement | null;
  if (!el) {
    formState.title += text;
    return;
  }
  const start = el.selectionStart ?? formState.title.length;
  const end = el.selectionEnd ?? start;
  formState.title =
    formState.title.substring(0, start) +
    text +
    formState.title.substring(end);
  // 恢复光标位置
  requestAnimationFrame(() => {
    el.selectionStart = el.selectionEnd = start + text.length;
    el.focus();
  });
}

/** 处理 title 区域的粘贴事件（支持粘贴图片） */
function handleTitlePaste(e: ClipboardEvent) {
  const items = e.clipboardData?.items;
  if (!items) return;
  for (const item of items) {
    if (isSupportedImageFile(item)) {
      e.preventDefault();
      const file = item.getAsFile();
      if (file) {
        uploadImageToTitle(file);
      }
      return;
    }
  }
}

/** n-upload 自定义上传：拿到原始 File 对象后调用上传 */
function handleTitleCustomRequest({ file }: { file: any }) {
  const rawFile = file?.file;
  if (rawFile instanceof File) {
    uploadImageToTitle(rawFile);
  }
}

// ===== 编辑弹窗：题目要求「编辑 + 实时预览」双栏 =====
/** 题目要求按图片语法分段：图片段直接渲染为缩略图（可单独删除），文本段走 Markdown 渲染 */
const titleSegments = computed(() => splitMarkdownSegments(formState.title));

/** 渲染文本段（纯文本 → HTML；图片段不经过这里） */
function renderTitleTextSegment(raw: string): string {
  return renderMarkdown(raw);
}

/** 删除预览中的某张图片：从题目要求中移除对应 Markdown 片段 */
function removeTitleImage(raw: string) {
  formState.title = removeImageSegment(formState.title, raw);
}

async function loadOrgs() {
  try {
    orgs.value = (await listOrganizations()) ?? [];
  } catch {
    // 拦截器统一处理
  }
}

async function loadChapters() {
  try {
    chapters.value = (await listChapters()) ?? [];
  } catch {
    // 拦截器统一处理
  }
}

function resetForm() {
  Object.assign(formState, {
    id: undefined,
    title: '',
    name: '',
    referenceAnswer: '',
    questionType: 'HANDS_ON',
    difficulty: 'EASY',
    score: 10,
    suggestedDuration: undefined,
    isOnline: false,
    visibleScope: 'PUBLIC',
    orgIds: [],
    recommendedGroupId: undefined,
    chapterId: undefined,
  });
  resetObjective();
  formRef.value?.restoreValidation();
}

function openCreate() {
  editingId.value = null;
  resetForm();
  loadOrgs();
  loadChapters();
  formVisible.value = true;
}

function openEdit(record: ExamQuestionDTO) {
  editingId.value = record.id;
  Object.assign(formState, {
    id: record.id,
    title: record.title,
    name: record.name,
    referenceAnswer: record.referenceAnswer,
    questionType: record.questionType ?? 'HANDS_ON',
    difficulty: record.difficulty,
    score: record.score,
    suggestedDuration: record.suggestedDuration,
    isOnline: record.isOnline,
    visibleScope: record.visibleScope || 'PUBLIC',
    orgIds: record.orgIds ?? [],
    recommendedGroupId: record.recommendedGroupId,
    chapterId: record.chapterId ?? undefined,
  });
  if (formState.questionType === 'OBJECTIVE') {
    deserializeObjective(record.objectiveContent);
  } else {
    resetObjective();
  }
  loadOrgs();
  loadChapters();
  formVisible.value = true;
}

async function handleSubmit() {
  try {
    await formRef.value?.validate();
  } catch {
    return false;
  }
  if (formState.visibleScope === 'ORGANIZATION' && !formState.orgIds?.length) {
    message.warning('请至少选择一个可见组织');
    return false;
  }
  submitting.value = true;
  try {
    // V11：客观题校验 + 序列化；上机题清空客观题内容
    let objectiveContentJson: string | undefined;
    if (formState.questionType === 'OBJECTIVE') {
      const err = validateObjective();
      if (err) {
        message.warning(err);
        submitting.value = false;
        return false;
      }
      objectiveContentJson = serializeObjective();
    } else {
      objectiveContentJson = undefined;
    }
    const scope = formState.visibleScope || 'PUBLIC';
    const orgIds = scope === 'ORGANIZATION' ? (formState.orgIds ?? []) : undefined;
    if (editingId.value != null) {
      const payload: ExamQuestionUpdateRequest = {
        title: formState.title,
        name: formState.name,
        referenceAnswer: formState.referenceAnswer,
        questionType: formState.questionType,
        objectiveContent: objectiveContentJson,
        difficulty: formState.difficulty,
        score: formState.score,
        suggestedDuration: formState.suggestedDuration,
        isOnline: formState.isOnline,
        visibleScope: scope,
        orgIds,
        recommendedGroupId: formState.recommendedGroupId,
        chapterId: formState.chapterId ?? null,
      };
      await examQuestionApi.updateExamQuestion(editingId.value, payload);
      message.success('已更新');
    } else {
      const payload: ExamQuestionCreateRequest = {
        title: formState.title,
        name: formState.name,
        referenceAnswer: formState.referenceAnswer,
        questionType: formState.questionType,
        objectiveContent: objectiveContentJson,
        difficulty: formState.difficulty,
        score: formState.score,
        suggestedDuration: formState.suggestedDuration,
        isOnline: formState.isOnline,
        visibleScope: scope,
        orgIds,
        recommendedGroupId: formState.recommendedGroupId,
        chapterId: formState.chapterId ?? null,
      };
      await examQuestionApi.createExamQuestion(payload);
      message.success('已创建');
    }
    formVisible.value = false;
    loadData();
  } catch {
    return false;
  } finally {
    submitting.value = false;
  }
  return false;
}

// ===================== 删除 =====================
function handleDelete(record: ExamQuestionDTO) {
  dialog.warning({
    title: '确认删除',
    content: `确定要删除题目吗？此操作不可恢复。`,
    positiveText: '删除',
    negativeText: '取消',
    async onPositiveClick() {
      await examQuestionApi.deleteExamQuestion(record.id);
      message.success('已删除');
      loadData();
    },
  });
}

// ===================== 上线/下线 =====================
async function handleToggleOnline(record: ExamQuestionDTO) {
  try {
    if (record.isOnline) {
      await examQuestionApi.offlineExamQuestion(record.id);
      message.success('已下线');
    } else {
      await examQuestionApi.onlineExamQuestion(record.id);
      message.success('已上线');
    }
    loadData();
  } catch {
    // 拦截器统一处理
  }
}

// ===================== 导出 =====================
async function handleExport() {
  try {
    const res: any = await examQuestionApi.listExamQuestions({
      keyword: keyword.value || undefined,
      difficulty: filterDifficulty.value,
      questionType: filterQuestionType.value,
      isOnline: filterIsOnline.value,
      current: 1,
      size: 10_000,
    });
    const rows = res?.records ?? [];
    exportTable<ExamQuestionDTO>({
      filename: `上机题目_${dayjs().format('YYYYMMDD')}`,
      columns: [
        { title: '题目要求', dataIndex: 'title' },
        { title: '难度', dataIndex: 'difficulty' },
        { title: '分值', dataIndex: 'score' },
        { title: '建议时长', dataIndex: 'suggestedDuration' },
        {
          title: '状态',
          dataIndex: 'isOnline',
          formatter: (v) => (v ? '已上线' : '未上线'),
        },
      ],
      data: rows,
    });
    message.success('已导出');
  } catch {
    // 拦截器统一处理
  }
}

// ===================== 辅助函数 =====================
function difficultyLabel(d?: string): string {
  return d === 'EASY' ? '易' : d === 'MEDIUM' ? '中' : '难';
}

function difficultyType(d?: string): 'success' | 'warning' | 'error' {
  return d === 'EASY' ? 'success' : d === 'MEDIUM' ? 'warning' : 'error';
}

/** 卡片里展示的题干摘要：去掉图片、分页标记与 Markdown 符号，保留前 110 字 */
function summarize(text?: string): string {
  if (!text) return '暂无题目要求';
  const plain = text
    .replaceAll(/!\[[^\]]*\]\([^)]*\)/g, '')
    .replaceAll(/<!--[\s\S]*?-->/g, ' ')
    .replaceAll(/\[([^\]]*)\]\([^)]*\)/g, '$1')
    .replaceAll(/[#>*`_~]/g, ' ')
    .replaceAll(/\s+/g, ' ')
    .trim();
  return plain.length > 110 ? `${plain.slice(0, 110)}…` : plain;
}

// ===================== 查看（卡片视图） =====================
function handleView(record: ExamQuestionDTO) {
  dialog.info({
    title: record.name,
    content: () =>
      h('div', { class: 'max-h-[60vh] overflow-auto text-sm' }, [
        h('div', { class: 'mb-3 text-gray-500' }, [
          `${difficultyLabel(record.difficulty)}  ·  分值 ${record.score}`,
          record.suggestedDuration ? `  ·  建议时长 ${record.suggestedDuration} 分钟` : '',
          record.isOnline ? '  ·  已上线' : '  ·  未上线',
          record.chapterName ? `  ·  章节 ${record.chapterName}` : '  ·  未关联章节',
        ]),
        h('div', { class: 'mb-1 font-medium' }, '题目要求'),
        h('div', { class: 'mb-3 whitespace-pre-wrap break-all' }, record.title || '—'),
        h('div', { class: 'mb-1 font-medium' }, '参考答案'),
        h('div', { class: 'whitespace-pre-wrap break-all' }, record.referenceAnswer || '—'),
      ]),
    positiveText: '关闭',
  });
}

// ===================== 分页（列表视图） =====================
const pagination = computed(() => ({
  page: current.value,
  pageSize: pageSize.value,
  itemCount: total.value,
  showSizePicker: true,
  pageSizes: [10, 20, 50],
  prefix: ({ itemCount }: { itemCount: number }) => `共 ${itemCount} 条`,
}));

// ===================== 表格列 =====================
const columns: DataTableColumns<ExamQuestionDTO> = [
  {
    title: '题目名称',
    key: 'name',
    width: 180,
    ellipsis: { tooltip: true },
  },
  {
    title: '题目要求',
    key: 'title',
    ellipsis: { tooltip: true },
    minWidth: 280,
  },
  {
    title: '难度',
    key: 'difficulty',
    width: 90,
    align: 'center',
    render: (row) =>
      h(
        NTag,
        { type: difficultyType(row.difficulty) },
        () => difficultyLabel(row.difficulty),
      ),
  },
  {
    title: '类型',
    key: 'questionType',
    width: 90,
    align: 'center',
    render: (row) =>
      h(
        NTag,
        { type: row.questionType === 'OBJECTIVE' ? 'info' : 'default' },
        () => (row.questionType === 'OBJECTIVE' ? '客观题' : '上机题'),
      ),
  },
  { title: '分值', key: 'score', width: 70, align: 'center' },
  {
    title: '建议时长(分)',
    key: 'suggestedDuration',
    width: 110,
    align: 'center',
  },
  {
    title: '上线状态',
    key: 'isOnline',
    width: 100,
    align: 'center',
    render: (row) =>
      h(
        NTooltip,
        { trigger: 'hover' },
        {
          trigger: () =>
            h(NSwitch, {
              value: row.isOnline,
              size: 'small',
              onClick: () => handleToggleOnline(row),
            }),
          default: () => (row.isOnline ? '点击下线' : '点击上线'),
        },
      ),
  },
  {
    title: '操作',
    key: 'action',
    width: 180,
    fixed: 'right',
    render: (row) =>
      h(NSpace, null, () => [
        h(
          NTooltip,
          { trigger: 'hover' },
          {
            trigger: () =>
              withDirectives(
                h(
                  NButton,
                  {
                    text: true,
                    type: 'primary',
                    size: 'small',
                    onClick: () => openEdit(row),
                  },
                  () => h(NIcon, null, () => h(EditIcon)),
                ),
                [[accessDirective!, 'exam:question:update']],
              ),
            default: () => '编辑',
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
                  {
                    text: true,
                    type: row.isOnline ? 'error' : 'success',
                    size: 'small',
                    onClick: () => handleToggleOnline(row),
                  },
                  () =>
                    h(NIcon, null, () =>
                      h(row.isOnline ? StopIcon : CheckCircleIcon),
                    ),
                ),
                [
                  [
                    accessDirective!,
                    row.isOnline
                      ? 'exam:question:offline'
                      : 'exam:question:online',
                  ],
                ],
              ),
            default: () => (row.isOnline ? '下线' : '上线'),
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
                  {
                    text: true,
                    size: 'small',
                    type: 'error',
                    onClick: () => handleDelete(row),
                  },
                  () => h(NIcon, null, () => h(DeleteIcon)),
                ),
                [[accessDirective!, 'exam:question:delete']],
              ),
            default: () => '删除',
          },
        ),
      ]),
  },
];

// 初始化
loadData();
</script>

<template>
  <div class="p-4">
    <PageHeader
      title="上机题目管理"
      :description="`共 ${total} 道题目 · 支持卡片与列表两种浏览方式`"
    >
      <template #extra>
        <n-button v-access="'exam:question:list'" @click="handleExport">
          <template #icon><n-icon><ExportIcon /></n-icon></template>
          导出
        </n-button>
        <n-button v-access="'exam:question:add'" type="primary" @click="openCreate">
          <template #icon><n-icon><AddIcon /></n-icon></template>
          新增题目
        </n-button>
      </template>
    </PageHeader>

    <!-- 搜索 + 筛选 + 视图切换（同一行，窄屏自动换行） -->
    <div
      class="mb-4 flex flex-wrap items-center gap-2 rounded-lg border border-gray-200 px-3 py-2 dark:border-gray-700"
    >
      <n-input
        v-model:value="keyword"
        placeholder="按题目关键字搜索"
        clearable
        style="width: 280px"
        @keydown.enter="handleSearch"
      >
        <template #prefix><n-icon><SearchIcon /></n-icon></template>
      </n-input>
      <n-select
        v-model:value="filterDifficulty"
        :options="difficultyOptions"
        placeholder="难度"
        clearable
        style="width: 100px"
      />
      <n-select
        v-model:value="filterQuestionType"
        :options="questionTypeOptions"
        placeholder="题型"
        clearable
        style="width: 120px"
      />
      <n-select
        v-model:value="filterIsOnline"
        :options="onlineOptions"
        placeholder="上线状态"
        clearable
        style="width: 110px"
      />
      <n-button @click="handleSearch">
        <template #icon><n-icon><SearchIcon /></n-icon></template>
        搜索
      </n-button>
      <n-button quaternary @click="resetFilters">重置</n-button>

      <div class="ml-auto flex items-center gap-1">
        <n-tooltip trigger="hover">
          <template #trigger>
            <n-button
              circle
              quaternary
              :type="viewMode === 'card' ? 'primary' : 'default'"
              aria-label="卡片视图"
              @click="setViewMode('card')"
            >
              <template #icon><n-icon><GridIcon /></n-icon></template>
            </n-button>
          </template>
          卡片视图
        </n-tooltip>
        <n-tooltip trigger="hover">
          <template #trigger>
            <n-button
              circle
              quaternary
              :type="viewMode === 'list' ? 'primary' : 'default'"
              aria-label="列表视图"
              @click="setViewMode('list')"
            >
              <template #icon><n-icon><ListIcon /></n-icon></template>
            </n-button>
          </template>
          列表视图
        </n-tooltip>
      </div>
    </div>

    <!-- 列表视图 -->
    <n-data-table
      v-if="viewMode === 'list'"
      :columns="columns"
      :data="dataSource"
      :loading="loading"
      :row-key="(row: ExamQuestionDTO) => row.id"
      :scroll-x="1000"
      remote
      :pagination="pagination"
      @update:page="(p: number) => handlePageChange(p, pageSize)"
      @update:page-size="(s: number) => handlePageChange(1, s)"
    />

    <!-- 卡片视图 -->
    <n-spin v-else :show="loading">
      <div
        v-if="dataSource.length"
        class="grid grid-cols-1 gap-4 sm:grid-cols-2 md:grid-cols-3 lg:grid-cols-4"
      >
        <n-card
          v-for="record in dataSource"
          :key="record.id"
          hoverable
          size="small"
          class="flex h-full flex-col"
        >
          <template #header>
            <div class="min-w-0">
              <div class="truncate font-medium" :title="record.name">
                {{ record.name || '未命名题目' }}
              </div>
              <div class="mt-1 flex flex-wrap items-center gap-1.5 text-xs text-gray-500">
                <n-tag
                  size="tiny"
                  :bordered="false"
                  :type="record.questionType === 'OBJECTIVE' ? 'info' : 'default'"
                >
                  {{ record.questionType === 'OBJECTIVE' ? '客观题' : '上机题' }}
                </n-tag>
                <span>分值 {{ record.score }}</span>
                <span v-if="record.suggestedDuration">
                  · {{ record.suggestedDuration }} 分钟
                </span>
                <span v-if="record.chapterName">· {{ record.chapterName }}</span>
              </div>
            </div>
          </template>
          <template #header-extra>
            <n-tag
              :type="difficultyType(record.difficulty)"
              size="small"
              :bordered="false"
            >
              {{ difficultyLabel(record.difficulty) }}
            </n-tag>
          </template>

          <p class="m-0 min-h-[60px] text-sm leading-6 text-gray-500 dark:text-gray-400">
            {{ summarize(record.title) }}
          </p>

          <template #footer>
            <div class="flex items-center justify-between gap-2">
              <n-tooltip trigger="hover">
                <template #trigger>
                  <div class="flex items-center gap-2">
                    <n-switch
                      :value="record.isOnline"
                      size="small"
                      @update:value="() => handleToggleOnline(record)"
                    />
                    <span
                      class="text-xs"
                      :class="record.isOnline ? 'text-green-600' : 'text-gray-400'"
                    >
                      {{ record.isOnline ? '已上线' : '未上线' }}
                    </span>
                  </div>
                </template>
                {{ record.isOnline ? '点击下线' : '点击上线' }}
              </n-tooltip>

              <div class="flex gap-1">
                <n-tooltip trigger="hover">
                  <template #trigger>
                    <n-button
                      v-access="'exam:question:list'"
                      text
                      type="primary"
                      size="small"
                      aria-label="查看"
                      @click="handleView(record)"
                    >
                      <template #icon><n-icon><EyeIcon /></n-icon></template>
                    </n-button>
                  </template>
                  查看
                </n-tooltip>
                <n-tooltip trigger="hover">
                  <template #trigger>
                    <n-button
                      v-access="'exam:question:update'"
                      text
                      type="primary"
                      size="small"
                      aria-label="编辑"
                      @click="openEdit(record)"
                    >
                      <template #icon><n-icon><EditIcon /></n-icon></template>
                    </n-button>
                  </template>
                  编辑
                </n-tooltip>
                <n-tooltip trigger="hover">
                  <template #trigger>
                    <n-button
                      v-access="record.isOnline ? 'exam:question:offline' : 'exam:question:online'"
                      text
                      :type="record.isOnline ? 'error' : 'success'"
                      size="small"
                      :aria-label="record.isOnline ? '下线' : '上线'"
                      @click="handleToggleOnline(record)"
                    >
                      <template #icon>
                        <n-icon>
                          <StopIcon v-if="record.isOnline" />
                          <CheckCircleIcon v-else />
                        </n-icon>
                      </template>
                    </n-button>
                  </template>
                  {{ record.isOnline ? '下线' : '上线' }}
                </n-tooltip>
                <n-tooltip trigger="hover">
                  <template #trigger>
                    <n-button
                      v-access="'exam:question:delete'"
                      text
                      size="small"
                      type="error"
                      aria-label="删除"
                      @click="handleDelete(record)"
                    >
                      <template #icon><n-icon><DeleteIcon /></n-icon></template>
                    </n-button>
                  </template>
                  删除
                </n-tooltip>
              </div>
            </div>
          </template>
        </n-card>
      </div>
      <n-empty v-else description="暂无题目">
        <template #extra>
          <n-button
            v-access="'exam:question:add'"
            size="small"
            @click="openCreate"
          >
            新增题目
          </n-button>
        </template>
      </n-empty>

      <!-- 分页 -->
      <div class="mt-4 flex justify-end">
        <n-pagination
          :page="current"
          :page-size="pageSize"
          :item-count="total"
          show-size-picker
          :page-sizes="[10, 20, 50]"
          @update:page="(p: number) => handlePageChange(p, pageSize)"
          @update:page-size="(s: number) => handlePageChange(1, s)"
        />
      </div>
    </n-spin>

    <!-- 新增/编辑弹窗 -->
    <n-modal
      v-model:show="formVisible"
      :title="editingId != null ? '编辑题目' : '新增题目'"
      preset="dialog"
      positive-text="确定"
      negative-text="取消"
      :positive-button-props="{ loading: submitting, type: 'primary' }"
      :style="{ width: '1000px', maxWidth: '96vw' }"
      :closable="true"
      :mask-closable="false"
      @positive-click="handleSubmit"
      @negative-click="() => (formVisible = false)"
    >
      <n-form ref="formRef" :model="formState" label-placement="top">
        <n-form-item label="题目名称" path="name">
          <n-input
            v-model:value="formState.name"
            placeholder="请输入题目名称（用于列表展示和识别）"
            :maxlength="256"
            clearable
          />
        </n-form-item>
        <n-form-item
          label="题目要求"
          path="title"
          :rule="{ required: true, message: '请输入题目要求（支持Markdown）' }"
        >
          <div class="md-edit-split w-full">
            <!-- 左：Markdown 源文本编辑（保留插入图片按钮 / 粘贴上传） -->
            <div class="md-edit-left">
              <div ref="titleTextareaRef" class="w-full">
                <n-input
                  v-model:value="formState.title"
                  type="textarea"
                  :autosize="{ minRows: 10, maxRows: 16 }"
                  placeholder="支持 Markdown，可用 &lt;!--page--&gt; 标记分页，支持粘贴图片"
                  @paste="handleTitlePaste"
                />
              </div>
              <div class="mt-2 flex items-center gap-3 w-full">
                <n-upload
                  :show-file-list="false"
                  :custom-request="handleTitleCustomRequest"
                  :accept="SUPPORTED_IMAGE_ACCEPT"
                >
                  <n-button :loading="uploadLoading" size="small">
                    <template #icon><n-icon><PictureIcon /></n-icon></template>
                    图片
                  </n-button>
                </n-upload>
                <span class="text-xs text-gray-500 leading-5">左侧编辑源文本，右侧实时预览；预览图中可单独删除图片。</span>
              </div>
            </div>
            <!-- 右：实时预览（图片直接显示，可删除） -->
            <div class="md-edit-preview">
              <div v-if="!formState.title" class="md-preview-empty">暂无题目要求</div>
              <template v-for="(seg, i) in titleSegments" :key="i">
                <div v-if="seg.type === 'image'" class="md-preview-image">
                  <img :src="seg.url" alt="预览图片" />
                  <n-button
                    size="tiny"
                    type="error"
                    quaternary
                    class="md-preview-remove"
                    @click="removeTitleImage(seg.raw)"
                  >
                    删除图片
                  </n-button>
                </div>
                <!-- eslint-disable-next-line vue/no-v-html -->
                <div
                  v-else
                  class="md-preview-text"
                  v-html="renderTitleTextSegment(seg.raw)"
                ></div>
              </template>
            </div>
          </div>
        </n-form-item>
        <n-form-item label="题目类型" path="questionType">
          <n-select
            v-model:value="formState.questionType"
            :options="questionTypeOptions"
            :disabled="editingId != null"
          />
        </n-form-item>
        <!-- 上机操作题：参考答案（评分依据） -->
        <n-form-item
          v-if="formState.questionType !== 'OBJECTIVE'"
          label="参考答案"
          path="referenceAnswer"
          :rule="{ required: true, message: '请输入参考答案' }"
        >
          <div class="w-full">
            <n-input
              v-model:value="formState.referenceAnswer"
              type="textarea"
              :autosize="{ minRows: 8, maxRows: 18 }"
              placeholder='JSON: {"commands":[{"command":"ls -la","required":true}]}&#10;或纯文本：&#10;ls -la&#10;cat /etc/hosts'
              style="width: 100%"
            />
            <div class="mt-2 text-xs text-gray-500 leading-5">
              支持两种格式：<br>
              ① JSON 格式（推荐，可逐条比对）：{&quot;commands&quot;:[{&quot;command&quot;:&quot;ls -la&quot;,&quot;required&quot;:true}]}；<br>
              ② 纯文本按行填写（每行一条命令，简单场景）。
            </div>
          </div>
        </n-form-item>
        <!-- 客观题：题干 + 选项 + 正确答案（QBK-03） -->
        <template v-else>
          <n-form-item label="客观题题干">
            <n-input
              v-model:value="objectiveStem"
              type="textarea"
              :autosize="{ minRows: 2, maxRows: 5 }"
              placeholder="客观题题干（可选，题目要求处也可描述）"
            />
          </n-form-item>
          <n-form-item label="题型" path="objectiveType">
            <n-select v-model:value="objectiveType" :options="objectiveTypeOptions" style="width: 160px" />
          </n-form-item>
          <n-form-item label="选项与正确答案" required>
            <div class="w-full">
              <div
                v-for="(opt, idx) in objectiveOptions"
                :key="idx"
                class="mb-2 flex items-center gap-2"
              >
                <n-checkbox
                  :checked="objectiveCorrectKeys.includes(opt.key)"
                  @update:checked="(v: boolean) => {
                    if (v) {
                      if (objectiveType !== 'MULTI') objectiveCorrectKeys = [opt.key!];
                      else objectiveCorrectKeys = [...objectiveCorrectKeys, opt.key!];
                    } else {
                      objectiveCorrectKeys = objectiveCorrectKeys.filter((k) => k !== opt.key);
                    }
                  }"
                >
                  {{ opt.key }}
                </n-checkbox>
                <n-input
                  v-model:value="opt.text"
                  placeholder="选项内容"
                  style="flex: 1"
                />
                <n-button size="small" quaternary type="error" @click="removeObjectOption(idx)">
                  删除
                </n-button>
              </div>
              <n-button size="small" dashed @click="addObjectiveOption">添加选项</n-button>
              <div class="mt-1 text-xs text-gray-500">
                勾选复选框标记正确答案；单选/判断只能勾一个，多选可勾多个。
              </div>
            </div>
          </n-form-item>
        </template>
        <n-row :gutter="16">
          <n-col :span="8">
            <n-form-item
              label="难度"
              path="difficulty"
              :rule="{ required: true, message: '请选择难度' }"
            >
              <n-select v-model:value="formState.difficulty" :options="difficultyOptions" />
            </n-form-item>
          </n-col>
          <n-col :span="8">
            <n-form-item
              label="分值"
              path="score"
              :rule="{ required: true, message: '请输入分值' }"
            >
              <n-input-number
                v-model:value="formState.score"
                :min="1"
                :max="100"
                style="width: 100%"
              />
            </n-form-item>
          </n-col>
          <n-col :span="8">
            <n-form-item label="建议时长(分)" path="suggestedDuration">
              <n-input-number
                v-model:value="formState.suggestedDuration"
                :min="1"
                :max="480"
                style="width: 100%"
              />
            </n-form-item>
          </n-col>
        </n-row>
        <n-row :gutter="16">
          <n-col :span="8">
            <n-form-item label="是否上线" path="isOnline">
              <n-switch v-model:value="formState.isOnline" />
            </n-form-item>
          </n-col>
          <n-col :span="8">
            <n-form-item label="可见范围" path="visibleScope">
              <n-select v-model:value="formState.visibleScope" :options="visibleScopeOptions" />
            </n-form-item>
          </n-col>
        </n-row>
        <n-row v-if="formState.visibleScope === 'ORGANIZATION'" :gutter="16">
          <n-col :span="24">
            <n-form-item
              label="可见组织"
              path="orgIds"
              :rule="{ required: true, type: 'array', min: 1, message: '请至少选择一个可见组织', trigger: 'change' }"
            >
              <div class="w-full">
                <n-tree-select
                  v-model:value="formState.orgIds"
                  :options="orgTreeOptions"
                  default-expand-all
                  multiple
                  placeholder="请选择可见组织（可多选）"
                  clearable
                  filterable
                  style="width: 100%"
                />
                <div class="mt-1 text-xs text-gray-500">选择可以查看此题目进行练习的组织（多选）</div>
              </div>
            </n-form-item>
          </n-col>
        </n-row>
        <n-row :gutter="16">
          <n-col :span="8">
            <n-form-item label="推荐命令分组ID" path="recommendedGroupId">
              <n-input-number
                v-model:value="formState.recommendedGroupId"
                :min="0"
                style="width: 100%"
                placeholder="可选"
              />
            </n-form-item>
          </n-col>
          <n-col :span="16">
            <n-form-item label="所属章节" path="chapterId">
              <n-select
                v-model:value="formState.chapterId"
                :options="chapterOptions"
                placeholder="选择章节（可选，用于上机练习章节解锁）"
                clearable
                filterable
                style="width: 100%"
              />
            </n-form-item>
          </n-col>
        </n-row>
      </n-form>
    </n-modal>
  </div>
</template>

<style scoped>
/* 编辑弹窗：左编辑 + 右预览 双栏 */
.md-edit-split {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
  gap: 12px;
}
@media (max-width: 900px) {
  .md-edit-split {
    grid-template-columns: minmax(0, 1fr);
  }
}
.md-edit-preview {
  border: 1px solid rgba(128, 128, 128, 0.25);
  border-radius: 6px;
  padding: 8px 10px;
  max-height: 380px;
  min-height: 160px;
  overflow: auto;
}
.md-preview-empty {
  color: #999;
  font-size: 12px;
  text-align: center;
  padding: 24px 0;
}
.md-preview-image {
  position: relative;
  margin: 4px 0;
  display: inline-flex;
  flex-direction: column;
  gap: 2px;
  max-width: 100%;
}
.md-preview-image img {
  max-width: 100%;
  max-height: 180px;
  border-radius: 6px;
  border: 1px solid rgba(0, 0, 0, 0.06);
}
.md-preview-text :deep(img) {
  max-width: 100%;
  border-radius: 6px;
}
</style>
