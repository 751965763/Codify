<script setup lang="ts">
/**
 * 学习卡片 - 学习页（仅保留学习功能）。
 * 复用学习卡片数据，按章节分组展示，仅提供「学习」与「查看」入口，
 * 不包含新增 / 编辑 / 删除 / 导出等管理操作。
 */
defineOptions({ name: 'CardsStudy' });
import { computed, onMounted, reactive, ref } from 'vue';
import { marked } from 'marked';
import { pageCards } from '#/api/system/card';
import type {
  LearningCardDTO,
} from '#/api/system/card';
import { listKnowledgePoints } from '#/api/system/knowledge-point';
import type {
  ChapterDTO,
  ChapterProgressVO,
  ProgressResponse,
} from '#/api/system/chapter';
import { getChapterProgress, listChapters } from '#/api/system/chapter';
import { BookIcon, EyeIcon } from '../../shellforge/icons';
import LearningDrawer from './LearningDrawer.vue';
import dayjs from 'dayjs';

const loading = ref(false);
const data = ref<LearningCardDTO[]>([]);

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

const knowledgePointOptions = ref<{ label: string; value: number }[]>([]);

// ===== 章节 / 进度 =====
const chapters = ref<ChapterDTO[]>([]);
const progress = ref<ProgressResponse | null>(null);
/** chapterId -> 是否解锁（派生自进度接口） */
const unlockMap = computed<Record<number, boolean>>(() => {
  const map: Record<number, boolean> = {};
  (progress.value?.chapters ?? []).forEach((ch: ChapterProgressVO) => {
    map[ch.chapterId] = ch.isUnlocked;
  });
  return map;
});

async function loadKnowledgePoints() {
  try {
    const list = await listKnowledgePoints();
    knowledgePointOptions.value = (list ?? []).map((k) => ({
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

async function loadProgress() {
  try {
    const res = await getChapterProgress();
    progress.value = res;
  } catch {
    progress.value = null;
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

// 卡片是否因所属章节未解锁而锁定
function isCardLocked(card: LearningCardDTO): boolean {
  if (card.chapterId == null) {
    return false;
  }
  return unlockMap.value[card.chapterId] === false;
}

// ===== 按章节分组卡片 =====
interface ChapterGroup {
  chapterId: number;
  chapterName: string;
  isUnlocked: boolean;
  totalCards: number;
  doneCards: number;
  percent: number;
  cards: LearningCardDTO[];
}

const hasFilters = computed(
  () => !!(filters.knowledgePointId || filters.difficulty || filters.tag),
);

const groupedCards = computed<ChapterGroup[]>(() => {
  const chapterList: ChapterGroup[] = (progress.value?.chapters ?? []).map(
    (ch) => ({
      chapterId: ch.chapterId,
      chapterName: ch.chapterName,
      isUnlocked: ch.isUnlocked,
      totalCards: ch.totalCards,
      doneCards: ch.doneCards,
      percent: ch.percent,
      cards: [] as LearningCardDTO[],
    }),
  );

  const unclassified: ChapterGroup = {
    chapterId: -1,
    chapterName: '未分配章节',
    isUnlocked: true,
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

function initExpandedNames() {
  const first = groupedCards.value.find(
    (c) => c.isUnlocked && c.cards.length > 0,
  );
  if (first) {
    expandedNames.value = [String(first.chapterId)];
  }
}

// ===== 学习 =====
const studyVisible = ref(false);
const studyCard = ref<LearningCardDTO | null>(null);

function openStudy(record: LearningCardDTO) {
  if (isCardLocked(record)) {
    return;
  }
  studyCard.value = record;
  studyVisible.value = true;
}

function onStudyFinished() {
  loadProgress();
  loadCards();
}

// ===== 详情（查看，支持图片）=====
const detailVisible = ref(false);
const detailRecord = ref<LearningCardDTO | null>(null);

function openDetail(record: LearningCardDTO) {
  detailRecord.value = record;
  detailVisible.value = true;
}

const renderedDetailContent = computed(() =>
  detailRecord.value?.content ? (marked.parse(detailRecord.value.content) as string) : '',
);

function difficultyText(d?: string) {
  return d === 'EASY' ? '简单' : d === 'HARD' ? '困难' : '中等';
}

function difficultyColor(d?: string) {
  return d === 'EASY' ? 'success' : d === 'HARD' ? 'error' : 'info';
}

function learningStatusText(s?: string) {
  return s === 'DONE' ? '已学完' : s === 'LEARNING' ? '学习中' : '未开始';
}

function truncateContent(content?: string) {
  const text = content ?? '';
  const plain = text
    .replace(/!\[[^\]]*\]\([^)]*\)/g, '[图片]')
    .replace(/[#*_`>]/g, '')
    .replace(/\s+/g, ' ')
    .trim();
  return plain.length > 100 ? `${plain.slice(0, 100)}...` : plain;
}

/** 时长展示：>=60 秒折算为分钟。 */
function formatDuration(sec?: number): string {
  if (!sec || sec <= 0) return '—';
  return sec >= 60 ? `${Math.round(sec / 60)} 分钟` : `${sec} 秒`;
}

onMounted(async () => {
  loadKnowledgePoints();
  loadChapters();
  await Promise.all([loadProgress(), loadCards()]);
  initExpandedNames();
});
</script>

<template>
  <div class="p-4">
    <!-- 标题 -->
    <div class="mb-4">
      <h2 class="text-lg font-medium">学习卡片 · 学习</h2>
      <p class="text-sm text-gray-500">
        按章节渐进式解锁：完成前一章节所有卡片后自动解锁下一章节。每张卡片需学满
        3 分钟，学习期间请保持窗口焦点（失焦将暂停计时）。
      </p>
    </div>

    <!-- 筛选栏 -->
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
          :disabled="!chapter.isUnlocked"
        >
          <template #header>
            <div class="flex items-center gap-3 w-full">
              <n-icon v-if="!chapter.isUnlocked" class="text-gray-400 shrink-0">
                <span>🔒</span>
              </n-icon>
              <n-icon v-else class="text-green-500 shrink-0">
                <span>✓</span>
              </n-icon>
              <span class="font-medium shrink-0">{{ chapter.chapterName }}</span>
              <div
                v-if="chapter.isUnlocked && chapter.chapterId !== -1 && chapter.totalCards > 0"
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

          <template #header-extra>
            <div class="flex items-center gap-2">
              <n-tag
                v-if="chapter.chapterId !== -1"
                :type="
                  !chapter.isUnlocked
                    ? 'warning'
                    : chapter.doneCards >= chapter.totalCards && chapter.totalCards > 0
                      ? 'success'
                      : 'warning'
                "
                size="small"
              >
                {{ !chapter.isUnlocked ? '未解锁' : `${chapter.doneCards}/${chapter.totalCards} 张` }}
              </n-tag>
              <n-tag v-else type="info" size="small">
                {{ chapter.cards.length }} 张
              </n-tag>
            </div>
          </template>

          <div
            v-if="!chapter.isUnlocked"
            class="flex items-center justify-center py-8 text-gray-400"
          >
            <span>完成前一章节的所有卡片后即可解锁</span>
          </div>

          <div v-else-if="chapter.cards.length" class="card-grid">
            <div
              v-for="record in chapter.cards"
              :key="record.id"
              class="card-grid-item"
              :class="{ 'card-locked': isCardLocked(record) }"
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
                        text
                        type="primary"
                        size="small"
                        @click.stop="openDetail(record)"
                      >
                        <template #icon><n-icon><EyeIcon /></n-icon></template>
                      </n-button>
                    </template>
                    查看
                  </n-tooltip>
                  <n-tooltip trigger="hover">
                    <template #trigger>
                      <n-button
                        text
                        type="primary"
                        size="small"
                        :disabled="isCardLocked(record)"
                        @click.stop="openStudy(record)"
                      >
                        <template #icon><n-icon><BookIcon /></n-icon></template>
                      </n-button>
                    </template>
                    学习
                  </n-tooltip>
                </template>
              </n-card>
            </div>
          </div>

          <n-empty
            v-else
            description="暂无卡片"
            class="py-6"
          />
        </n-collapse-item>
      </n-collapse>

      <n-empty v-else description="暂无学习卡片" />
    </n-spin>

    <!-- 学习对话框（替代原抽屉） -->
    <LearningDrawer
      v-model:show="studyVisible"
      :card="studyCard"
      @finished="onStudyFinished"
    />

    <!-- 详情（查看，支持图片） -->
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
  </div>
</template>

<style scoped>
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
.card-grid-item.card-locked {
  opacity: 0.55;
  filter: grayscale(0.4);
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
