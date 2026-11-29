<script setup lang="ts">
defineOptions({ name: 'PracticeStatistics' });
import { computed, h, ref } from 'vue';
import type { DataTableColumns } from 'naive-ui';
import { NAlert, NButton, NCard, NDataTable, NSpin, NTag } from 'naive-ui';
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

const sections = computed<Array<{
  title: string;
  dimension: StatDimension;
  items: StatItem[];
}>>(() => [
  { title: '组织分布', dimension: 'org', items: stats.value?.byOrg ?? [] },
  { title: '章节分布', dimension: 'chapter', items: stats.value?.byChapter ?? [] },
  { title: '状态分布', dimension: 'status', items: stats.value?.byStatus ?? [] },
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

function handleDrill(
  section: { title: string; dimension: StatDimension },
  item: StatItem,
) {
  activeDimension.value = section.dimension;
  activeId.value = item.id;
  activeLabel.value = `${section.title} · ${item.name}（${item.count} 条）`;
  detailCurrent.value = 1;
  detailRows.value = [];
  detailTotal.value = 0;
  loadDetail();
}

function handleDetailPageChange(page: number, size: number) {
  detailCurrent.value = page;
  detailPageSize.value = size;
  loadDetail();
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
const STATUS_TYPE_MAP: Record<string, 'success' | 'info' | 'warning' | 'default'> = {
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
    minWidth: 150,
    render: (row) => row.questionName || row.questionTitle || '—',
  },
  {
    title: '用户',
    key: 'userRealName',
    width: 110,
    render: (row) => row.userRealName || row.username || '—',
  },
  {
    title: '组织',
    key: 'orgName',
    width: 120,
    render: (row) => row.orgName || '—',
  },
  {
    title: '主机',
    key: 'hostName',
    width: 120,
    render: (row) => row.hostName || row.hostIp || '—',
  },
  {
    title: '状态',
    key: 'status',
    width: 100,
    align: 'center',
    render: (row) =>
      h(NTag, { type: statusType(row.status), size: 'small' }, () =>
        statusLabel(row.status),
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

// 数据加载放 setup 顶层，不放 onMounted
loadStats();
</script>

<template>
  <div class="p-4">
    <div class="mb-4">
      <h2 class="text-lg font-medium">上机统计</h2>
      <p class="mt-1 text-sm text-muted-foreground">
        按组织 / 章节 / 状态统计上机会话数量，点击数字查看明细
      </p>
    </div>

    <n-spin :show="statsLoading">
      <n-alert v-if="statsError" type="error" class="mb-4" :bordered="false">
        <template #header>
          <div class="flex w-full items-center justify-between gap-4">
            <span>统计数据加载失败，请重试。</span>
            <n-button size="tiny" @click="loadStats">重试</n-button>
          </div>
        </template>
      </n-alert>
      <!-- 总会话数 -->
      <n-card v-if="!statsError" class="mb-4 border-border bg-card" size="small">
        <div class="flex items-baseline gap-3">
          <span class="text-sm text-muted-foreground">上机会话总数</span>
          <span class="text-3xl font-semibold text-primary">
            {{ stats?.totalSessions ?? 0 }}
          </span>
        </div>
      </n-card>

      <!-- 三个统计区块 -->
      <div v-if="!statsError" class="mb-4 grid grid-cols-1 gap-4 lg:grid-cols-3">
        <n-card
          v-for="section in sections"
          :key="section.dimension"
          class="border-border bg-card"
          size="small"
          :title="section.title"
        >
          <div v-if="section.items.length" class="flex flex-col gap-1">
            <div
              v-for="item in section.items"
              :key="String(item.id)"
              class="flex items-center justify-between rounded px-2 py-1.5 hover:bg-muted/40"
            >
              <span class="truncate text-sm" :title="item.name">{{ item.name }}</span>
              <n-button
                text
                type="primary"
                size="small"
                @click="handleDrill(section, item)"
              >
                {{ item.count }}
              </n-button>
            </div>
          </div>
          <div v-else class="py-2 text-sm text-muted-foreground">暂无数据</div>
        </n-card>
      </div>
    </n-spin>

    <!-- 明细会话记录 -->
    <n-card v-if="activeDimension !== null" class="border-border bg-card" size="small">
      <template #header>
        <div class="flex items-center justify-between">
          <span>明细会话记录 · {{ activeLabel }}</span>
          <n-button size="tiny" tertiary @click="activeDimension = null">收起</n-button>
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
        :scroll-x="960"
        remote
        :pagination="detailPagination"
        @update:page="(p: number) => handleDetailPageChange(p, detailPageSize)"
        @update:page-size="(s: number) => handleDetailPageChange(1, s)"
      />
      <div
        v-if="!detailLoading && detailRows.length === 0"
        class="py-4 text-center text-sm text-muted-foreground"
      >
        暂无数据
      </div>
    </n-card>
  </div>
</template>
