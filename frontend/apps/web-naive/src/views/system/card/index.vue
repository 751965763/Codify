<script setup lang="ts">
defineOptions({ name: 'Cards' });
import { computed, h, onMounted, reactive, ref } from 'vue';
import { marked } from 'marked';
import { useRouter } from 'vue-router';
import type { FormInst } from 'naive-ui';
import { useMessage, useDialog, useThemeVars } from 'naive-ui';
const message = useMessage();
const dialog = useDialog();

// ===================== 图片上传（卡片内容支持粘贴图片） =====================
const contentTextareaRef = ref<HTMLElement | null>(null);
const uploadLoading = ref(false);

/** 上传图片到服务器，返回 Markdown 图片语法插入到内容光标位置 */
async function uploadImageToContent(file: File) {
  if (!isSupportedImageFile(file)) {
    message.warning(IMAGE_UPLOAD_TYPE_HINT);
    return;
  }
  uploadLoading.value = true;
  try {
    // 使用 @vben/request 内置 upload：自动构造 FormData 并设置
    // Content-Type: multipart/form-data（手动覆盖会被默认 application/json 顶替，导致后端报 not a multipart request）
    const res: any = await requestClient.upload('/upload', { file });
    // requestClient 为 responseReturn:'data' + defaultResponseInterceptor，
    // 成功时返回内层 data 字段：{ filename, url }，URL 在 res.url
    const url =
      res?.url ??
      res?.data?.url ??
      res?.data?.data?.url ??
      (typeof res === 'string' ? res : null);
    if (!url) {
      message.error('上传失败：未获取到图片地址');
      return;
    }
    const mdImg = `![${file.name}](${url})`;
    insertContentAtCursor(mdImg);
    message.success('图片已插入');
  } catch (err: unknown) {
    console.error('[CardImageUpload] 上传异常:', err);
    message.error('图片上传失败');
  } finally {
    uploadLoading.value = false;
  }
}

/** 在内容 textarea 光标位置插入文本 */
function insertContentAtCursor(text: string) {
  const root = contentTextareaRef.value;
  // ref 绑定在包裹 n-input 的 <div> 上，因此 root 为 HTMLElement；
  // 防御性判断：若拿到的是组件实例（无 querySelector），则退化为追加。
  const el = (
    root && typeof (root as any).querySelector === 'function'
      ? (root as HTMLElement).querySelector('textarea')
      : null
  ) as HTMLTextAreaElement | null;
  if (!el) {
    formState.content = (formState.content ?? '') + text;
    return;
  }
  const start = el.selectionStart ?? (formState.content ?? '').length;
  const end = el.selectionEnd ?? start;
  formState.content =
    (formState.content ?? '').substring(0, start) +
    text +
    (formState.content ?? '').substring(end);
  requestAnimationFrame(() => {
    try {
      el.selectionStart = el.selectionEnd = start + text.length;
      el.focus();
    } catch {
      // el 已失效则忽略
    }
  });
}

/** 处理内容区域的粘贴事件（支持粘贴图片） */
function handleContentPaste(e: ClipboardEvent) {
  const items = e.clipboardData?.items;
  if (!items) return;
  for (const item of items) {
    if (isSupportedImageFile(item)) {
      e.preventDefault();
      const file = item.getAsFile();
      if (file) {
        uploadImageToContent(file);
      }
      return;
    }
  }
}

/** 详情弹窗内容按 Markdown 渲染（支持图片） */
const renderedDetailContent = computed(() =>
  detailRecord.value?.content ? (marked.parse(detailRecord.value.content) as string) : '',
);

// ===== 编辑弹窗：内容「编辑 + 实时预览」双栏 =====
/** 编辑中的内容按图片语法分段：图片段直接渲染为缩略图（可单独删除），文本段走 Markdown 渲染 */
const contentSegments = computed(() => splitMarkdownSegments(formState.content));

/** 渲染文本段（纯文本 → HTML；图片段不经过这里） */
function renderTextSegment(raw: string): string {
  return marked.parse(raw) as string;
}

/** 删除预览中的某张图片：从内容中移除对应 Markdown 片段 */
function removeContentImage(raw: string) {
  formState.content = removeImageSegment(formState.content, raw);
}
import { exportTable } from '#/utils/export';
import { requestClient } from '#/api/request';
import { IMAGE_UPLOAD_TYPE_HINT, isSupportedImageFile } from '#/utils/image-upload';
import {
  removeImageSegment,
  splitMarkdownSegments,
} from '#/utils/markdown-segments';
import dayjs from 'dayjs';
import {
  createCard,
  deleteCard,
  pageCards,
  updateCard,
} from '#/api/system/card';
import type {
  LearningCardCreateRequest,
  LearningCardDTO,
  LearningCardUpdateRequest,
} from '#/api/system/card';
import { listKnowledgePoints } from '#/api/system/knowledge-point';
import type { ChapterDTO } from '#/api/system/chapter';
import { listChapters } from '#/api/system/chapter';
import type { KnowledgePointDTO } from '#/api/system/knowledge-point';
import {
  AddIcon,
  BookIcon,
  CheckCircleIcon,
  DeleteIcon,
  DownloadIcon,
  EditIcon,
  EyeIcon,
} from '../../codify/icons';
import LearningDrawer from './LearningDrawer.vue';

const loading = ref(false);
const data = ref<LearningCardDTO[]>([]);

const router = useRouter();

// 统计卡片主题变量：naive 的 --n-* CSS 变量只挂在组件根元素上，
// 普通 div 取不到会回退硬编码白色；用 useThemeVars 显式注入以跟随亮/暗主题。
const themeVars = useThemeVars();
const statCardVars = computed(() => ({
  '--sf-stat-bg': themeVars.value.cardColor,
  '--sf-stat-border': themeVars.value.dividerColor,
  '--sf-stat-text3': themeVars.value.textColor3,
}));

/** 跳转到知识点管理页（学习卡片模块的附属页面）。 */
function goKnowledgePoints() {
  router.push('/cards/knowledge-points');
}

const filters = reactive<{
  knowledgePointId?: number;
  difficulty?: string;
  tag?: string;
}>({
  knowledgePointId: undefined,
  difficulty: undefined,
  tag: '',
});

const difficultyOptions = [
  { label: '简单', value: 'EASY' },
  { label: '中等', value: 'MEDIUM' },
  { label: '困难', value: 'HARD' },
];

/**
 * 背景色选项：7 种渐变色。
 * 每个渐变在 135deg（左上→右下）方向上保留原有两色的基础上，
 * 于右下角追加第三个色标，使色彩更丰富、过渡更有层次。
 */
const bgColorOptions = [
  { label: '淡蓝', value: 'linear-gradient(135deg, #e0f0ff, #b0d8ff, #7fb6f0)' },
  { label: '淡青', value: 'linear-gradient(135deg, #e0fff8, #b0f0e0, #7fd8c4)' },
  { label: '淡灰', value: 'linear-gradient(135deg, #f0f0f0, #d0d0d0, #aab2c0)' },
  { label: '淡紫', value: 'linear-gradient(135deg, #f0e0ff, #d0b0f0, #b088e0)' },
  { label: '淡红', value: 'linear-gradient(135deg, #ffe0e0, #f0b0b0, #e890a8)' },
  { label: '浅蓝', value: 'linear-gradient(135deg, #e8f4fd, #a0d2f5, #6fb6ec)' },
  { label: '浅灰', value: 'linear-gradient(135deg, #f5f5f5, #e0e0e0, #c6d0dc)' },
];

/** 根据 bgColor 值查找对应的 label */
function bgColorLabel(value?: string): string {
  const found = bgColorOptions.find((o) => o.value === value);
  return found?.label ?? '';
}

const knowledgePointOptions = ref<{ label: string; value: number }[]>([]);

// ===== 章节（管理页仅按章节分组展示，不做渐进式解锁；解锁逻辑只在「学习」页生效） =====
const chapters = ref<ChapterDTO[]>([]);
const chapterOptions = computed(() =>
  chapters.value.map((c) => ({ label: c.name, value: c.id })),
);

async function loadKnowledgePoints() {
  try {
    const list = await listKnowledgePoints();
    knowledgePointOptions.value = (list ?? []).map((k: KnowledgePointDTO) => ({
      label: k.name,
      value: k.id,
    }));
  } catch {
    // ignore
  }
}

async function loadChapters() {
  try {
    const list = await listChapters();
    chapters.value = list ?? [];
  } catch {
    // 无 chapter:list 权限（如学员）时静默降级，章节筛选为空
    chapters.value = [];
  }
}

async function loadCards() {
  loading.value = true;
  try {
    const res = await pageCards({
      knowledgePointId: filters.knowledgePointId,
      difficulty: filters.difficulty,
      tag: filters.tag || undefined,
      current: 1,
      size: 10000,
    });
    data.value = res?.records ?? [];
  } catch {
    // 错误由拦截器统一处理
  } finally {
    loading.value = false;
  }
}

function handleSearch() {
  loadCards();
}

function handleReset() {
  filters.knowledgePointId = undefined;
  filters.difficulty = undefined;
  filters.tag = '';
  loadCards();
}

// ===== 汇总统计（由当前加载的卡片与章节本地计算，不依赖进度接口） =====
const summary = computed(() => {
  const totalCards = data.value.length;
  const doneCards = data.value.filter((c) => c.learningStatus === 'DONE').length;
  const totalChapters = chapters.value.length;
  const percent =
    totalCards > 0 ? Math.round((doneCards / totalCards) * 100) : 0;
  return { totalCards, doneCards, totalChapters, percent };
});

// ===== 按章节分组卡片 =====
interface ChapterGroup {
  chapterId: number;
  chapterName: string;
  totalCards: number;
  doneCards: number;
  percent: number;
  cards: LearningCardDTO[];
}

const hasFilters = computed(
  () => !!(filters.knowledgePointId || filters.difficulty || filters.tag),
);

const groupedCards = computed<ChapterGroup[]>(() => {
  const chapterList: ChapterGroup[] = chapters.value.map((c) => ({
    chapterId: c.id,
    chapterName: c.name,
    totalCards: 0,
    doneCards: 0,
    percent: 0,
    cards: [] as LearningCardDTO[],
  }));

  const unclassified: ChapterGroup = {
    chapterId: -1,
    chapterName: '未分配章节',
    totalCards: 0,
    doneCards: 0,
    percent: 0,
    cards: [],
  };

  const chapterMap = new Map(chapterList.map((c) => [c.chapterId, c]));
  for (const card of data.value) {
    if (card.chapterId != null && chapterMap.has(card.chapterId)) {
      chapterMap.get(card.chapterId)!.cards.push(card);
    } else {
      unclassified.cards.push(card);
    }
  }

  // 按卡片学习状态本地统计每章完成度
  for (const group of [...chapterList, unclassified]) {
    group.totalCards = group.cards.length;
    group.doneCards = group.cards.filter((c) => c.learningStatus === 'DONE').length;
    group.percent =
      group.totalCards > 0
        ? Math.round((group.doneCards / group.totalCards) * 100)
        : 0;
  }

  // 有筛选条件时仅展示包含匹配卡片的章节
  if (hasFilters.value) {
    const result = chapterList.filter((c) => c.cards.length > 0);
    if (unclassified.cards.length > 0) result.push(unclassified);
    return result;
  }

  const result = [...chapterList];
  if (unclassified.cards.length > 0) result.push(unclassified);
  return result;
});

function chapterPercent(ch: ChapterGroup): number {
  if (ch.totalCards === 0) return 0;
  return ch.percent || Math.round((ch.doneCards / ch.totalCards) * 100);
}

// ===== 折叠面板展开项 =====
const expandedNames = ref<string[]>([]);

function handleExpandedNamesChange(names: string[]) {
  expandedNames.value = names;
}

/** 默认展开第一个有卡片的章节 */
function initExpandedNames() {
  const first = groupedCards.value.find((c) => c.cards.length > 0);
  if (first) {
    expandedNames.value = [String(first.chapterId)];
  }
}

// ---- 新增 / 编辑 ----
const formVisible = ref(false);
const editingId = ref<number | null>(null);
const submitting = ref(false);
const formRef = ref<FormInst | null>(null);
const formState = reactive<
  LearningCardCreateRequest & { id?: number }
>({
  id: undefined,
  title: '',
  content: '',
  difficulty: 'EASY',
  tags: '',
  bgColor: undefined,
  chapterId: undefined,
  requiredDurationSec: 180,
  knowledgePointIds: [],
});

function resetForm() {
  Object.assign(formState, {
    id: undefined,
    title: '',
    content: '',
    difficulty: 'EASY',
    tags: '',
    bgColor: undefined,
    chapterId: undefined,
    requiredDurationSec: 180,
    knowledgePointIds: [],
  });
  formRef.value?.restoreValidation();
}

function openCreate() {
  editingId.value = null;
  resetForm();
  formVisible.value = true;
}

function openEdit(record: LearningCardDTO) {
  editingId.value = record.id;
  Object.assign(formState, {
    id: record.id,
    title: record.title,
    content: record.content ?? '',
    difficulty: record.difficulty ?? 'EASY',
    tags: record.tags ?? '',
    bgColor: record.bgColor ?? undefined,
    chapterId: record.chapterId ?? undefined,
    requiredDurationSec: record.requiredDurationSec ?? 15,
    knowledgePointIds: record.knowledgePointIds ?? [],
  });
  formVisible.value = true;
}

async function handleSubmit() {
  try {
    await formRef.value?.validate();
  } catch {
    return false;
  }
  submitting.value = true;
  try {
    if (editingId.value) {
      const payload: LearningCardUpdateRequest = {
        title: formState.title,
        content: formState.content,
        difficulty: formState.difficulty,
        tags: formState.tags || undefined,
        bgColor: formState.bgColor || undefined,
        chapterId: formState.chapterId,
        requiredDurationSec: formState.requiredDurationSec,
        knowledgePointIds: formState.knowledgePointIds,
      };
      await updateCard(editingId.value, payload);
      message.success('已更新');
    } else {
      const payload: LearningCardCreateRequest = {
        title: formState.title,
        content: formState.content,
        difficulty: formState.difficulty,
        tags: formState.tags || undefined,
        bgColor: formState.bgColor || undefined,
        chapterId: formState.chapterId,
        requiredDurationSec: formState.requiredDurationSec,
        knowledgePointIds: formState.knowledgePointIds,
      };
      await createCard(payload);
      message.success('已创建');
    }
    formVisible.value = false;
    loadCards();
  } catch {
    return false;
  } finally {
    submitting.value = false;
  }
  return false;
}

function handleDelete(record: LearningCardDTO) {
  dialog.warning({
    title: '确认删除',
    content: `确定要删除学习卡片「${record.title}」吗？`,
    positiveText: '删除',
    negativeText: '取消',
    async onPositiveClick() {
      await deleteCard(record.id);
      message.success('已删除');
      loadCards();
    },
  });
}

// ---- 学习抽屉 ----
const drawerVisible = ref(false);
const studyCard = ref<LearningCardDTO | null>(null);

function openStudy(record: LearningCardDTO) {
  studyCard.value = record;
  drawerVisible.value = true;
}

function onStudyFinished() {
  // 学习结束：刷新卡片列表（学习状态）
  loadCards();
}

// ---- 详情弹窗 ----
const detailVisible = ref(false);
const detailRecord = ref<LearningCardDTO | null>(null);

function openDetail(record: LearningCardDTO) {
  detailRecord.value = record;
  detailVisible.value = true;
}

function difficultyText(d?: string) {
  return d === 'EASY' ? '简单' : d === 'HARD' ? '困难' : '中等';
}

function difficultyColor(d?: string) {
  return d === 'EASY' ? 'success' : d === 'HARD' ? 'error' : 'info';
}

function truncateContent(content?: string) {
  const text = content ?? '';
  // 去掉 Markdown 图片/基础语法，避免在列表摘要中显示原始标记
  const plain = text
    .replace(/!\[[^\]]*\]\([^)]*\)/g, '[图片]')
    .replace(/[#*_`>]/g, '')
    .replace(/\s+/g, ' ')
    .trim();
  return plain.length > 100 ? `${plain.slice(0, 100)}...` : plain;
}

function learningStatusText(s?: string) {
  return s === 'DONE' ? '已学完' : s === 'LEARNING' ? '学习中' : '未开始';
}

/** 时长展示：>=60 秒折算为分钟。 */
function formatDuration(sec?: number): string {
  if (!sec || sec <= 0) return '—';
  return sec >= 60 ? `${Math.round(sec / 60)} 分钟` : `${sec} 秒`;
}

// ---- 导出 ----
async function handleExport() {
  try {
    const res = await pageCards({ current: 1, size: 10000 });
    const rows = res?.records ?? [];
    exportTable<LearningCardDTO>({
      filename: `学习卡片列表_${dayjs().format('YYYYMMDD')}`,
      columns: [
        { title: '标题', dataIndex: 'title' },
        {
          title: '难度',
          dataIndex: 'difficulty',
          formatter: (v) => difficultyText(v),
        },
        { title: '标签', dataIndex: 'tags', formatter: (v) => v || '' },
        {
          title: '所属章节',
          dataIndex: 'chapterName',
          formatter: (v) => v || '',
        },
        {
          title: '要求时长(秒)',
          dataIndex: 'requiredDurationSec',
          formatter: (v) => (v == null ? '' : String(v)),
        },
        {
          title: '关联知识点',
          dataIndex: 'knowledgePointNames',
          formatter: (v) => (Array.isArray(v) ? v.join(',') : ''),
        },
        {
          title: '状态',
          dataIndex: 'status',
          formatter: (v) => (v === 1 ? '启用' : '禁用'),
        },
      ],
      data: rows,
    });
    message.success('已导出');
  } catch {
    // 拦截器已统一提示
  }
}

onMounted(async () => {
  loadKnowledgePoints();
  await Promise.all([loadChapters(), loadCards()]);
  initExpandedNames();
});
</script>

<template>
  <div class="p-4">
    <!-- 标题 -->
    <div class="mb-4">
      <h2 class="text-lg font-medium">学习卡片</h2>
      <p class="text-sm text-gray-500">
        新增 / 管理学习卡片并查看学习状态；按章节渐进式解锁的学习流程仅在「学习」页生效
      </p>
    </div>

    <!-- 顶部统计 Banner -->
    <div class="mb-4 grid grid-cols-2 gap-3 md:grid-cols-4" :style="statCardVars">
      <div class="stat-card">
        <div class="stat-label">已完成卡片</div>
        <div class="stat-value">
          <span class="text-green-500">{{ summary.doneCards }}</span>
          <span class="stat-divider">/</span>
          <span>{{ summary.totalCards }}</span>
        </div>
      </div>
      <div class="stat-card">
        <div class="stat-label">章节总数</div>
        <div class="stat-value">
          <span class="text-blue-500">{{ summary.totalChapters }}</span>
          <span class="stat-unit">章</span>
        </div>
      </div>
      <div class="stat-card">
        <div class="stat-label">总体进度</div>
        <div class="stat-value">
          <span class="text-orange-500">{{ summary.percent }}</span>
          <span class="stat-unit">%</span>
        </div>
      </div>
      <div class="stat-card">
        <div class="stat-label">剩余卡片</div>
        <div class="stat-value">
          <span class="text-red-500">{{ summary.totalCards - summary.doneCards }}</span>
          <span class="stat-unit">张</span>
        </div>
      </div>
    </div>

    <!-- 筛选 + 操作栏 -->
    <div class="mb-4 flex flex-wrap items-center gap-3">
      <n-select
        v-model:value="filters.knowledgePointId"
        clearable
        placeholder="知识点"
        style="width: 180px"
        :options="knowledgePointOptions"
      />
      <n-select
        v-model:value="filters.difficulty"
        clearable
        placeholder="难度"
        style="width: 140px"
        :options="difficultyOptions"
      />
      <n-input
        v-model:value="filters.tag"
        placeholder="标签（模糊）"
        clearable
        style="width: 180px"
        @keydown.enter="handleSearch"
      />
      <n-button @click="handleSearch">搜索</n-button>
      <n-button @click="handleReset">重置</n-button>
      <n-button v-access="'knowledge:list'" @click="goKnowledgePoints">
        管理知识点
      </n-button>
      <n-button v-access="'card:export'" @click="handleExport">
        <template #icon><n-icon><DownloadIcon /></n-icon></template>
        导出
      </n-button>
      <n-button v-access="'card:add'" type="primary" class="ml-auto" @click="openCreate">
        <template #icon><n-icon><AddIcon /></n-icon></template>
        新增卡片
      </n-button>
    </div>

    <!-- 章节折叠 + 卡片网格 -->
    <n-spin :show="loading">
      <n-collapse
        v-if="groupedCards.length"
        :expanded-names="expandedNames"
        arrow-placement="right"
        @update:expanded-names="handleExpandedNamesChange"
      >
        <n-collapse-item
          v-for="chapter in groupedCards"
          :key="String(chapter.chapterId)"
          :name="String(chapter.chapterId)"
        >
          <!-- 章节标题：图标 + 名称 + 进度条 -->
          <template #header>
            <div class="flex items-center gap-3 w-full">
              <n-icon class="text-green-500 shrink-0">
                <CheckCircleIcon />
              </n-icon>
              <span class="font-medium shrink-0">{{ chapter.chapterName }}</span>
              <!-- 章节进度条（仅真实章节且有卡片时显示） -->
              <div
                v-if="chapter.chapterId !== -1 && chapter.totalCards > 0"
                class="chapter-progress"
              >
                <n-progress
                  type="line"
                  :percentage="chapterPercent(chapter)"
                  :show-indicator="false"
                  :height="6"
                  :border-radius="3"
                  :status="
                    chapter.doneCards >= chapter.totalCards && chapter.totalCards > 0
                      ? 'success'
                      : 'default'
                  "
                />
              </div>
            </div>
          </template>

          <!-- 章节统计标签 -->
          <template #header-extra>
            <div class="flex items-center gap-2">
              <n-tag
                v-if="chapter.chapterId !== -1"
                :type="
                  chapter.doneCards >= chapter.totalCards && chapter.totalCards > 0
                    ? 'success'
                    : 'warning'
                "
                size="small"
              >
                {{ `${chapter.doneCards}/${chapter.totalCards} 张` }}
              </n-tag>
              <n-tag v-else type="info" size="small">
                {{ chapter.cards.length }} 张
              </n-tag>
            </div>
          </template>

          <!-- 卡片网格（管理页不做解锁拦截，全部可查看/管理） -->
          <div v-if="chapter.cards.length" class="card-grid">
            <div
              v-for="record in chapter.cards"
              :key="record.id"
              class="card-grid-item"
            >
              <n-card
                hoverable
                class="h-full"
                :style="{ background: record.bgColor || 'linear-gradient(135deg, #f8fafc, #e2e8f0)' }"
                @click="openDetail(record)"
              >
                <template #header>
                  <div class="flex items-center justify-between gap-2">
                    <span class="truncate card-title-text" :title="record.title || '未命名卡片'">
                      {{ record.title || '未命名卡片' }}
                    </span>
                    <n-tag :type="difficultyColor(record.difficulty)">
                      {{ difficultyText(record.difficulty) }}
                    </n-tag>
                  </div>
                </template>
                <div class="mb-2 flex flex-wrap gap-1 card-tags-row">
                  <n-tag v-for="name in record.knowledgePointNames || []" :key="name" type="info">
                    {{ name }}
                  </n-tag>
                  <n-tag
                    v-for="t in (record.tags || '').split(',').map((s) => s.trim()).filter(Boolean)"
                    :key="t"
                    type="default"
                  >
                    {{ t }}
                  </n-tag>
                  <n-tag
                    v-if="record.requiredDurationSec"
                    size="small"
                    type="info"
                    :bordered="false"
                  >
                    需学 {{ formatDuration(record.requiredDurationSec) }}
                  </n-tag>
                  <n-tag
                    v-if="record.learningStatus"
                    size="small"
                    :type="record.learningStatus === 'DONE' ? 'success' : 'warning'"
                    :bordered="false"
                  >
                    {{ learningStatusText(record.learningStatus) }}
                  </n-tag>
                </div>
                <p class="mb-0 line-clamp-4 card-content-text text-sm text-gray-600">
                  {{ truncateContent(record.content) || '暂无内容' }}
                </p>
                <template #action>
                  <n-tooltip trigger="hover">
                    <template #trigger>
                      <n-button
                        v-access="'card:list'"
                        text
                        type="primary"
                        size="small"
                        @click.stop="openDetail(record)"
                      >
                        <template #icon><n-icon><EyeIcon /></n-icon></template>
                      </n-button>
                    </template>
                    详情
                  </n-tooltip>
                  <n-tooltip trigger="hover">
                    <template #trigger>
                      <n-button
                        text
                        type="primary"
                        size="small"
                        @click.stop="openStudy(record)"
                      >
                        <template #icon><n-icon><BookIcon /></n-icon></template>
                      </n-button>
                    </template>
                    学习
                  </n-tooltip>
                  <n-tooltip trigger="hover">
                    <template #trigger>
                      <n-button
                        v-access="'card:update'"
                        text
                        type="primary"
                        size="small"
                        @click.stop="openEdit(record)"
                      >
                        <template #icon><n-icon><EditIcon /></n-icon></template>
                      </n-button>
                    </template>
                    编辑
                  </n-tooltip>
                  <n-tooltip trigger="hover">
                    <template #trigger>
                      <n-button
                        v-access="'card:delete'"
                        text
                        type="error"
                        size="small"
                        @click.stop="handleDelete(record)"
                      >
                        <template #icon><n-icon><DeleteIcon /></n-icon></template>
                      </n-button>
                    </template>
                    删除
                  </n-tooltip>
                </template>
              </n-card>
            </div>
          </div>

          <!-- 无卡片 -->
          <n-empty
            v-else
            :description="hasFilters ? '暂无匹配卡片' : '暂无卡片'"
            class="py-6"
          />
        </n-collapse-item>
      </n-collapse>

      <n-empty v-else description="暂无学习卡片" />
    </n-spin>

    <!-- 新增 / 编辑 卡片 -->
    <n-modal
      v-model:show="formVisible"
      :title="editingId ? '编辑卡片' : '新增卡片'"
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
        <n-form-item
          label="标题"
          path="title"
          :rule="{ required: true, message: '请输入标题' }"
        >
          <n-input v-model:value="formState.title" />
        </n-form-item>
        <n-form-item
          label="内容"
          path="content"
          :rule="{ required: true, message: '请输入内容' }"
        >
          <div class="md-edit-split w-full">
            <!-- 左：Markdown 源文本编辑（保留粘贴图片 / 光标插入） -->
            <div class="md-edit-left">
              <div ref="contentTextareaRef" class="w-full">
                <n-input
                  v-model:value="formState.content"
                  type="textarea"
                  :autosize="{ minRows: 10, maxRows: 16 }"
                  placeholder="支持在内容中粘贴图片（图片将以 Markdown 形式插入）"
                  @paste="handleContentPaste"
                />
              </div>
              <div class="mt-1 text-xs text-gray-500">左侧编辑源文本，右侧实时预览；预览图中可单独删除图片。</div>
            </div>
            <!-- 右：实时预览（图片直接显示，可删除） -->
            <div class="md-edit-preview">
              <div v-if="!formState.content" class="md-preview-empty">暂无内容</div>
              <template v-for="(seg, i) in contentSegments" :key="i">
                <div v-if="seg.type === 'image'" class="md-preview-image">
                  <img :src="seg.url" alt="预览图片" />
                  <n-button
                    size="tiny"
                    type="error"
                    quaternary
                    class="md-preview-remove"
                    @click="removeContentImage(seg.raw)"
                  >
                    删除图片
                  </n-button>
                </div>
                <!-- eslint-disable-next-line vue/no-v-html -->
                <div
                  v-else
                  class="md-preview-text"
                  v-html="renderTextSegment(seg.raw)"
                ></div>
              </template>
            </div>
          </div>
        </n-form-item>
        <n-form-item
          label="难度"
          path="difficulty"
          :rule="{ required: true, message: '请选择难度' }"
        >
          <n-select v-model:value="formState.difficulty" :options="difficultyOptions" />
        </n-form-item>
        <n-form-item label="所属章节" path="chapterId">
          <n-select
            v-model:value="formState.chapterId"
            clearable
            placeholder="可选（未分配则不计入章节进度）"
            style="width: 100%"
            :options="chapterOptions"
          />
        </n-form-item>
        <n-form-item
          label="要求学习时长(秒)"
          path="requiredDurationSec"
          :rule="{ required: true, type: 'number', min: 15, message: '需 >= 15 秒' }"
        >
          <n-input-number
            v-model:value="formState.requiredDurationSec"
            :min="15"
            :step="15"
            placeholder="默认 180（3 分钟）"
          />
          <span class="ml-2 text-xs text-gray-400">标准 180 秒（3 分钟），实际学习按下限 180 秒执行</span>
        </n-form-item>
        <n-form-item label="背景色" path="bgColor">
          <n-select
            v-model:value="formState.bgColor"
            :options="bgColorOptions"
            placeholder="请选择卡片背景色"
            clearable
            :render-label="(option: { label: string; value: string }) => h('div', { class: 'flex items-center gap-2' }, () => [
              h('span', { class: 'inline-block h-4 w-4 rounded border border-gray-300', style: { background: option.value } }),
              h('span', null, () => option.label),
            ])"
          />
        </n-form-item>
        <n-form-item label="标签" path="tags">
          <n-input v-model:value="formState.tags" placeholder="逗号分隔，如 Linux,网络" />
        </n-form-item>
        <n-form-item label="关联知识点" path="knowledgePointIds">
          <n-select
            v-model:value="formState.knowledgePointIds"
            multiple
            :options="knowledgePointOptions"
            placeholder="可选"
            style="width: 100%"
          />
        </n-form-item>
      </n-form>
    </n-modal>

    <!-- 卡片详情 -->
    <n-modal
      v-model:show="detailVisible"
      title="卡片详情"
      preset="card"
      :style="{ width: '640px' }"
      :closable="true"
      :mask-closable="true"
    >
      <template v-if="detailRecord">
        <n-descriptions :column="1" bordered size="small">
          <n-descriptions-item label="标题">
            {{ detailRecord.title }}
          </n-descriptions-item>
          <n-descriptions-item label="难度">
            <n-tag :type="difficultyColor(detailRecord.difficulty)">
              {{ difficultyText(detailRecord.difficulty) }}
            </n-tag>
          </n-descriptions-item>
          <n-descriptions-item label="所属章节">
            {{ detailRecord.chapterName || '未分配' }}
          </n-descriptions-item>
          <n-descriptions-item label="要求时长">
            {{ detailRecord.requiredDurationSec ? formatDuration(detailRecord.requiredDurationSec) : '—' }}
          </n-descriptions-item>
          <n-descriptions-item label="学习状态">
            <n-tag :type="detailRecord.learningStatus === 'DONE' ? 'success' : detailRecord.learningStatus === 'LEARNING' ? 'warning' : 'default'">
              {{ learningStatusText(detailRecord.learningStatus) }}
            </n-tag>
            <span
              v-if="detailRecord.accumulatedDurationSec != null"
              class="ml-2 text-gray-500"
            >
              已学 {{ detailRecord.accumulatedDurationSec }} 秒
            </span>
          </n-descriptions-item>
          <n-descriptions-item label="背景色">
            <div class="flex items-center gap-2">
              <span
                class="inline-block h-4 w-4 rounded border border-gray-300"
                :style="{ background: detailRecord.bgColor || 'linear-gradient(135deg, #f8fafc, #e2e8f0)' }"
              />
              <span>{{ bgColorLabel(detailRecord.bgColor) || '默认' }}</span>
            </div>
          </n-descriptions-item>
          <n-descriptions-item label="关联知识点">
            <n-space wrap>
              <n-tag
                v-for="name in detailRecord.knowledgePointNames || []"
                :key="name"
                type="info"
              >
                {{ name }}
              </n-tag>
              <span
                v-if="
                  !(
                    detailRecord.knowledgePointNames &&
                    detailRecord.knowledgePointNames.length
                  )
                "
                >—</span
              >
            </n-space>
          </n-descriptions-item>
          <n-descriptions-item label="状态">
            <n-tag :type="detailRecord.status === 1 ? 'success' : 'error'">
              {{ detailRecord.status === 1 ? '启用' : '禁用' }}
            </n-tag>
          </n-descriptions-item>
          <n-descriptions-item label="创建时间">
            {{
              detailRecord.createdAt
                ? dayjs(detailRecord.createdAt).format('YYYY-MM-DD HH:mm:ss')
                : '—'
            }}
          </n-descriptions-item>
        </n-descriptions>
          <div class="mt-3">
            <div class="mb-1 text-gray-500">内容</div>
            <div
              class="card-detail-md max-h-80 overflow-auto whitespace-pre-wrap break-words rounded bg-gray-50 p-3 text-sm dark:bg-gray-800"
              v-html="renderedDetailContent"
            ></div>
          </div>
      </template>
    </n-modal>

    <!-- 学习抽屉 -->
    <LearningDrawer
      v-model:show="drawerVisible"
      :card="studyCard"
      @finished="onStudyFinished"
    />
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
  border: 1px solid var(--sf-stat-border, rgba(0, 0, 0, 0.08));
  border-radius: 6px;
  padding: 8px 10px;
  max-height: 380px;
  min-height: 160px;
  overflow: auto;
  background: var(--sf-stat-bg, transparent);
}
.md-preview-empty {
  color: var(--sf-stat-text3, #999);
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

.stat-card {
  padding: 12px 16px;
  border-radius: 8px;
  background: var(--sf-stat-bg, #fff);
  border: 1px solid var(--sf-stat-border, rgba(0, 0, 0, 0.06));
  transition: box-shadow 0.2s;
}
.stat-card:hover {
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.08);
}
.stat-label {
  font-size: 12px;
  color: var(--sf-stat-text3, #999);
  margin-bottom: 6px;
}
.stat-value {
  font-size: 22px;
  font-weight: 600;
  line-height: 1.2;
}
.stat-divider {
  margin: 0 4px;
  color: var(--sf-stat-text3, #ccc);
  font-weight: 400;
}
.stat-unit {
  font-size: 14px;
  color: var(--sf-stat-text3, #999);
  margin-left: 2px;
  font-weight: 400;
}

.chapter-progress {
  width: 120px;
  flex-shrink: 0;
}

.card-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(280px, 1fr));
  gap: 16px;
}
.card-grid-item {
  min-width: 0;
  min-height: 180px;
}
.card-title-text {
  min-height: 24px;
  display: inline-block;
}
.card-content-text {
  min-height: 56px;
  display: block;
}
.card-tags-row {
  min-height: 24px;
}
.card-detail-md :deep(img) {
  max-width: 100%;
  height: auto;
  border-radius: 6px;
  margin: 6px 0;
  border: 1px solid rgba(0, 0, 0, 0.06);
}
.card-detail-md :deep(p) {
  margin: 0 0 6px;
}
.card-detail-md :deep(ul),
.card-detail-md :deep(ol) {
  padding-left: 20px;
  margin: 0 0 6px;
}
</style>
