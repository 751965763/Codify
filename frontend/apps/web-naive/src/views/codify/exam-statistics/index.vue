<script setup lang="ts">
defineOptions({ name: 'PracticeStatistics' });
import { computed, h, ref } from 'vue';
import type { DataTableColumns } from 'naive-ui';
import {
  NAlert,
  NButton,
  NCard,
  NDataTable,
  NEmpty,
  NIcon,
  NSpin,
  NTag,
} from 'naive-ui';
import dayjs from 'dayjs';

import {
  getExamStatistics,
  getExamStatisticsDetail,
  type ExamRecordPage,
  type ExamStatisticsVO,
  type StatDimension,
  type StatItem,
} from '#/api/codify/exam-statistics';
import type { ExamRecordDTO } from '#/api/codify/exam-record';

import PageHeader from '../components/PageHeader.vue';
import { RefreshIcon } from '../icons';

// ===================== 聚合统计 =====================
const statsLoading = ref(false);
const statsError = ref(false);
const stats = ref<ExamStatisticsVO | null>(null);

async function loadStats() {
  statsLoading.value = true;
  statsError.value = false;
  try {
    stats.value = await getExamStatistics();
  } catch {
    statsError.value = true;
  } finally {
    statsLoading.value = false;
  }
}

interface StatSection {
  color: string;
  dimension: StatDimension;
  items: StatItem[];
  title: string;
}

const sections = computed<StatSection[]>(() => [
  {
    color: 'hsl(var(--codify-primary))',
    title: '组织分布',
    dimension: 'org',
    items: stats.value?.byOrg ?? [],
  },
  {
    color: '#10b981',
    title: '章节分布',
    dimension: 'chapter',
    items: stats.value?.byChapter ?? [],
  },
  {
    color: '#f59e0b',
    title: '状态分布',
    dimension: 'status',
    items: stats.value?.byStatus ?? [],
  },
]);

function sectionTotal(section: StatSection): number {
  return section.items.reduce((sum, item) => sum + (item.count ?? 0), 0);
}

function barWidth(section: StatSection, item: StatItem): string {
  const max = Math.max(1, ...section.items.map((i) => i.count ?? 0));
  return `${Math.max(4, ((item.count ?? 0) / max) * 100)}%`;
}

function countByStatus(status: string): number {
  return (
    stats.value?.byStatus.find((item) => String(item.id) === status)?.count ?? 0
  );
}

const metrics = computed(() => [
  {
    label: '上机会话总数',
    value: stats.value?.totalSessions ?? 0,
    suffix: '次',
    hint: '当前全部练习会话',
  },
  {
    label: '进行中',
    value: countByStatus('IN_PROGRESS'),
    suffix: '次',
    hint: '尚未提交的会话',
  },
  {
    label: '已评分',
    value: countByStatus('GRADED'),
    suffix: '次',
    hint: '已完成自动或人工评分',
  },
  {
    label: '覆盖组织',
    value: stats.value?.byOrg.length ?? 0,
    suffix: '个',
    hint: '按组织维度统计',
  },
]);

// ===================== 明细下钻 =====================
const activeDimension = ref<StatDimension | null>(null);
const activeId = ref<number | string | null>(null);
const activeLabel = ref('');

const detailLoading = ref(false);
const detailError = ref(false);
const detailRows = ref<ExamRecordDTO[]>([]);
const detailTotal = ref(0);
const detailCurrent = ref(1);
const detailPageSize = ref(20);
let detailRequestId = 0;

async function loadDetail() {
  if (activeDimension.value == null || activeId.value == null) {
    return;
  }
  const requestId = ++detailRequestId;
  detailLoading.value = true;
  detailError.value = false;
  try {
    const res: ExamRecordPage = await getExamStatisticsDetail({
      dimension: activeDimension.value,
      id: activeId.value,
      current: detailCurrent.value,
      size: detailPageSize.value,
    });
    if (requestId === detailRequestId) {
      detailRows.value = res?.records ?? [];
      detailTotal.value = res?.total ?? 0;
    }
  } catch {
    if (requestId === detailRequestId) {
      detailError.value = true;
    }
  } finally {
    if (requestId === detailRequestId) {
      detailLoading.value = false;
    }
  }
}

function handleDrill(section: StatSection, item: StatItem) {
  activeDimension.value = section.dimension;
  activeId.value = item.id;
  activeLabel.value = `${section.title} · ${item.name}（${item.count} 条）`;
  detailCurrent.value = 1;
  detailRows.value = [];
  detailTotal.value = 0;
  void loadDetail();
}

function handleDetailPageChange(page: number, size: number) {
  detailCurrent.value = page;
  detailPageSize.value = size;
  void loadDetail();
}

const detailPagination = computed(() => ({
  page: detailCurrent.value,
  pageSize: detailPageSize.value,
  itemCount: detailTotal.value,
  showSizePicker: true,
  pageSizes: [10, 20, 50],
  prefix: ({ itemCount }: { itemCount?: number }) => `共 ${itemCount ?? 0} 条记录`,
}));

// ===================== 状态标签 =====================
const STATUS_TYPE_MAP: Record<string, 'default' | 'info' | 'success' | 'warning'> =
  {
    GRADED: 'success',
    SUBMITTED: 'info',
    IN_PROGRESS: 'warning',
    ABANDONED: 'default',
  };

const STATUS_LABEL_MAP: Record<string, string> = {
  GRADED: '已评分',
  SUBMITTED: '已提交',
  IN_PROGRESS: '进行中',
  ABANDONED: '已关闭',
};

function statusType(status?: string) {
  return STATUS_TYPE_MAP[status ?? ''] ?? 'default';
}

function statusLabel(status?: string) {
  return STATUS_LABEL_MAP[status ?? ''] ?? status ?? '—';
}

// ===================== 明细表格列 =====================
const detailColumns: DataTableColumns<ExamRecordDTO> = [
  {
    title: '题目名称',
    key: 'questionName',
    minWidth: 160,
    ellipsis: { tooltip: true },
    render: (row) => row.questionName || row.questionTitle || '—',
  },
  {
    title: '学生',
    key: 'userRealName',
    width: 110,
    render: (row) => row.userRealName || row.username || '—',
  },
  {
    title: '组织',
    key: 'orgName',
    width: 120,
    ellipsis: { tooltip: true },
    render: (row) => row.orgName || '—',
  },
  {
    title: '状态',
    key: 'status',
    width: 100,
    align: 'center',
    render: (row) =>
      h(
        NTag,
        { type: statusType(row.status), size: 'small' },
        () => statusLabel(row.status),
      ),
  },
  {
    title: '得分',
    key: 'displayScore',
    width: 80,
    align: 'center',
    render: (row) => {
      const shown = row.displayScore ?? row.manualScore ?? row.score;
      return shown == null ? '—' : String(shown);
    },
  },
  {
    title: '提交时间',
    key: 'endTime',
    width: 170,
    align: 'center',
    render: (row) =>
      row.endTime ? dayjs(row.endTime).format('YYYY-MM-DD HH:mm:ss') : '—',
  },
];

loadStats();
</script>

<template>
  <div class="p-4">
    <div class="mx-auto max-w-[1400px]">
      <PageHeader
        title="上机任务统计"
        description="按组织、章节与状态拆解上机会话，点击任一条目可下钻到明细记录"
      >
        <template #extra>
          <n-button :loading="statsLoading" @click="loadStats">
            <template #icon><n-icon><RefreshIcon /></n-icon></template>
            刷新
          </n-button>
        </template>
      </PageHeader>

      <n-spin :show="statsLoading">
        <n-alert v-if="statsError" type="error" class="mb-4" :bordered="false">
          <template #header>
            <div class="flex w-full items-center justify-between gap-4">
              <span>统计数据加载失败，请重试。</span>
              <n-button size="tiny" @click="loadStats">重试</n-button>
            </div>
          </template>
        </n-alert>

        <template v-else>
          <!-- KPI -->
          <div class="mb-4 grid grid-cols-2 gap-3 md:grid-cols-4">
            <div
              v-for="item in metrics"
              :key="item.label"
              class="rounded-xl border border-[hsl(var(--codify-border))] bg-[hsl(var(--codify-surface))] px-4 py-3 transition-colors hover:border-[hsl(var(--codify-primary))]"
            >
              <div class="text-xs text-[hsl(var(--codify-muted))]">
                {{ item.label }}
              </div>
              <div class="mt-1 flex items-baseline gap-1">
                <span class="text-2xl font-semibold tracking-tight">
                  {{ item.value }}
                </span>
                <span class="text-xs text-[hsl(var(--codify-muted))]">
                  {{ item.suffix }}
                </span>
              </div>
              <div class="mt-1 truncate text-[11px] text-[hsl(var(--codify-muted))]">
                {{ item.hint }}
              </div>
            </div>
          </div>

          <!-- 三个维度分布 -->
          <div class="mb-4 grid grid-cols-1 gap-4 xl:grid-cols-3">
            <n-card
              v-for="section in sections"
              :key="section.dimension"
              size="small"
              class="border-[hsl(var(--codify-border))] bg-[hsl(var(--codify-surface))]"
            >
              <template #header>
                <div class="flex items-center justify-between gap-2">
                  <span class="font-medium">{{ section.title }}</span>
                  <n-tag size="small" :bordered="false">
                    {{ sectionTotal(section) }} 条
                  </n-tag>
                </div>
              </template>

              <div
                v-if="section.items.length"
                class="flex max-h-[300px] flex-col gap-1 overflow-auto pr-1"
              >
                <button
                  v-for="item in section.items"
                  :key="String(item.id)"
                  type="button"
                  class="flex w-full items-center gap-3 rounded-lg px-2 py-1.5 text-left transition-colors hover:bg-gray-500/10"
                  :aria-label="`查看 ${section.title} · ${item.name} 的明细`"
                  @click="handleDrill(section, item)"
                >
                  <span
                    class="w-24 shrink-0 truncate text-xs text-[hsl(var(--codify-muted))]"
                    :title="item.name"
                  >
                    {{ item.name }}
                  </span>
                  <span
                    class="h-1.5 min-w-0 flex-1 overflow-hidden rounded-full bg-[hsl(var(--codify-border))]"
                  >
                    <span
                      class="block h-full rounded-full transition-all"
                      :style="{ background: section.color, width: barWidth(section, item) }"
                    />
                  </span>
                  <span class="w-10 shrink-0 text-right text-sm font-medium tabular-nums">
                    {{ item.count }}
                  </span>
                </button>
              </div>
              <n-empty v-else size="small" description="暂无数据" class="py-6" />
            </n-card>
          </div>
        </template>
      </n-spin>

      <!-- 明细会话记录 -->
      <n-card
        v-if="activeDimension !== null"
        class="mt-4 border-[hsl(var(--codify-border))] bg-[hsl(var(--codify-surface))]"
        size="small"
      >
        <template #header>
          <div class="flex flex-wrap items-center justify-between gap-2">
            <span class="font-medium">明细会话记录 · {{ activeLabel }}</span>
            <n-button size="tiny" tertiary @click="activeDimension = null">
              收起
            </n-button>
          </div>
        </template>

        <n-alert v-if="detailError" type="error" class="mb-3" :bordered="false">
          <template #header>
            <div class="flex w-full items-center justify-between gap-4">
              <span>明细加载失败，请重试。</span>
              <n-button size="tiny" @click="loadDetail">重试</n-button>
            </div>
          </template>
        </n-alert>

        <n-data-table
          :columns="detailColumns"
          :data="detailRows"
          :loading="detailLoading"
          :row-key="(row: ExamRecordDTO) => row.id"
          :scroll-x="760"
          remote
          :pagination="detailPagination"
          @update:page="(p: number) => handleDetailPageChange(p, detailPageSize)"
          @update:page-size="(s: number) => handleDetailPageChange(1, s)"
        />
        <div
          v-if="!detailLoading && detailRows.length === 0"
          class="py-4 text-center text-sm text-[hsl(var(--codify-muted))]"
        >
          暂无数据
        </div>
      </n-card>
    </div>
  </div>
</template>