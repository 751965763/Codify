<script setup lang="ts">
defineOptions({ name: 'Rank' });
import { h, onMounted, reactive, ref } from 'vue';
import { NButton, NIcon, NTag, NTooltip, useMessage } from 'naive-ui';
import { exportTable } from '#/utils/export';
import dayjs from 'dayjs';
import { rankList, userSessions, rankDisplayName } from '#/api/system/rank';
import type { RankRecord, RankVO } from '#/api/system/rank';
import { EyeIcon } from '../../codify/icons';

const message = useMessage();

const loading = ref(false);
const data = ref<RankVO[]>([]);

// 客户端分页：数据一次性全量加载，由 naive-ui 自动管理分页
const pagination = reactive({
  pageSize: 20,
  showSizePicker: true,
  pageSizes: [10, 20, 50],
});

const detailPagination = reactive({ pageSize: 10 });

async function loadRank() {
  loading.value = true;
  try {
    const list = await rankList();
    data.value = list ?? [];
  } catch {
    // 错误由拦截器统一处理
  } finally {
    loading.value = false;
  }
}

// ---- 明细抽屉 ----
const detailVisible = ref(false);
const detailLoading = ref(false);
const detailUserName = ref('');
const detailData = ref<RankRecord[]>([]);

async function openDetail(record: RankVO) {
  detailUserName.value = rankDisplayName(record);
  detailVisible.value = true;
  detailLoading.value = true;
  detailData.value = [];
  try {
    const list = await userSessions(record.userId);
    detailData.value = list ?? [];
  } catch {
    message.error('加载练习明细失败');
  } finally {
    detailLoading.value = false;
  }
}

// ---- 导出（导出当前已加载排名） ----
function handleExport() {
  try {
    const rows = data.value ?? [];
    exportTable<RankVO>({
      filename: `练习排行_${dayjs().format('YYYYMMDD')}`,
      columns: [
        { title: '排名', dataIndex: 'rank' },
        {
          title: '昵称',
          dataIndex: 'nickname',
          formatter: (_v: any, row: RankVO) => rankDisplayName(row),
        },
        { title: '练习次数', dataIndex: 'sessionCount' },
        { title: '总分', dataIndex: 'totalScore' },
      ],
      data: rows,
    });
    message.success('已导出');
  } catch {
    // 无需处理
  }
}

const columns = [
  {
    title: '排名',
    dataIndex: 'rank',
    key: 'rank',
    width: 90,
    align: 'center' as const,
    render: (row: RankVO) => {
      if (row.rank === 1) {
        return h(
          NTag,
          { color: { color: 'rgba(234,179,8,0.15)', textColor: '#ca8a04' }, bordered: false },
          () => `No.${row.rank}`,
        );
      }
      if (row.rank === 2) {
        return h(NTag, { type: 'info', bordered: false }, () => `No.${row.rank}`);
      }
      return h(NTag, { type: 'default', bordered: false }, () => `No.${row.rank}`);
    },
  },
  {
    title: '昵称',
    dataIndex: 'nickname',
    key: 'nickname',
    width: 140,
    ellipsis: true,
    render: (row: RankVO) => rankDisplayName(row),
  },
  {
    title: '用户名',
    dataIndex: 'username',
    key: 'username',
    width: 120,
    ellipsis: true,
  },
  {
    title: '已评分练习数',
    dataIndex: 'sessionCount',
    key: 'sessionCount',
    width: 130,
    align: 'center' as const,
    sorter: (a: RankVO, b: RankVO) => (a.sessionCount ?? 0) - (b.sessionCount ?? 0),
  },
  {
    title: '总分',
    dataIndex: 'totalScore',
    key: 'totalScore',
    width: 120,
    align: 'center' as const,
    sorter: (a: RankVO, b: RankVO) => (a.totalScore ?? 0) - (b.totalScore ?? 0),
  },
  {
    title: '操作',
    key: 'action',
    width: 140,
    fixed: 'right' as const,
    render: (row: RankVO) =>
      h(
        NTooltip,
        { trigger: 'hover' },
        {
          trigger: () =>
            h(
              NButton,
              { text: true, type: 'primary', size: 'small', onClick: () => openDetail(row) },
              () => h(NIcon, null, () => h(EyeIcon)),
            ),
          default: () => '练习明细',
        },
      ),
  },
];

const detailColumns = [
  { title: '记录ID', dataIndex: 'recordId', key: 'recordId', width: 85 },
  { title: '题目', dataIndex: 'questionTitle', key: 'questionTitle', ellipsis: true },
  {
    title: '主机',
    key: 'host',
    width: 160,
    render: (row: RankRecord) => row.hostName || row.hostIp || '—',
  },
  { title: '开始时间', dataIndex: 'startTime', key: 'startTime', width: 170 },
  { title: '时长(秒)', dataIndex: 'durationSec', key: 'durationSec', width: 100 },
  { title: '得分', dataIndex: 'displayScore', key: 'displayScore', width: 90 },
  { title: '状态', dataIndex: 'status', key: 'status', width: 110 },
];

onMounted(loadRank);
</script>

<template>
  <div class="p-4">
    <div class="mb-4 flex items-center justify-between">
      <span class="text-gray-500">
        按练习真实得分（含教师改分）降序排列，并列名次相同（稠密排名）。
      </span>
      <n-space>
        <n-button v-access="'rank:refresh'" :loading="loading" @click="loadRank">
          刷新
        </n-button>
        <n-button v-access="'rank:export'" @click="handleExport">
          导出
        </n-button>
      </n-space>
    </div>

    <n-data-table
      :columns="columns"
      :data="data"
      :loading="loading"
      :row-key="(row: RankVO) => row.userId"
      :pagination="pagination"
      :scroll-x="800"
    />

      <n-drawer v-model:show="detailVisible" width="900">
      <n-drawer-content :title="`${detailUserName} 的练习明细`" :native-scrollbar="true">
        <n-data-table
          :columns="detailColumns"
          :data="detailData"
          :loading="detailLoading"
          :row-key="(row: RankRecord) => row.recordId"
          :pagination="detailPagination"
          :scroll-x="900"
        />
      </n-drawer-content>
    </n-drawer>
  </div>
</template>
