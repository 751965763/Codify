<script setup lang="ts">
defineOptions({ name: 'SystemOperationlog' });
import { computed, h, onDeactivated, reactive, ref } from 'vue';
import { NButton, NTag, useDialog, useMessage } from 'naive-ui';
import {
  operationLogApi,
  type SysOperationLogDTO,
  type OperationLogPageParams,
} from '#/api/codify/operation-log';
import dayjs from 'dayjs';
import { DeleteIcon, DownloadIcon, EyeIcon, SearchIcon } from '../icons';

const message = useMessage();
const dialog = useDialog();
const loading = ref(false);
const data = ref<SysOperationLogDTO[]>([]);
const total = ref(0);

// 查询参数
const query = reactive<OperationLogPageParams>({
  page: 1,
  size: 20,
  username: undefined,
  operType: undefined,
  keyword: undefined,
  startTime: undefined,
  endTime: undefined,
});

// 日期范围选择（naive-ui n-date-picker datetimerange 返回 [number, number] 时间戳）
const dateRange = ref<[number, number] | null>(null);

// 操作类型选项（与后端 OperTypeEnum 对齐；SHARE_* 为分享功能写入的自定义类型）
const operTypeOptions = [
  { label: '查询', value: 'QUERY' },
  { label: '新增', value: 'ADD' },
  { label: '修改', value: 'UPDATE' },
  { label: '删除', value: 'DELETE' },
  { label: '登录', value: 'LOGIN' },
  { label: '导出', value: 'EXPORT' },
  { label: '上线', value: 'ONLINE' },
  { label: '下线', value: 'OFFLINE' },
  { label: '分享访问', value: 'SHARE_VIEW' },
  { label: '撤销分享', value: 'SHARE_REVOKE' },
  { label: '其他', value: 'OTHER' },
];

// 操作类型 value → 中文标签（表格/详情渲染用；DB 存英文枚举名）
const operTypeTextMap: Record<string, string> = Object.fromEntries(
  operTypeOptions.map((o) => [o.value, o.label]),
);

// 未知类型统一显示为「其他」，避免列表出现英文枚举名
function operTypeText(value: string | null | undefined) {
  if (!value) return '其他';
  return operTypeTextMap[value] ?? '其他';
}

// 操作类型 naive-ui tag type 映射
const operTypeTypeMap: Record<
  string,
  'info' | 'success' | 'warning' | 'error' | 'default'
> = {
  QUERY: 'info',
  ADD: 'success',
  UPDATE: 'warning',
  DELETE: 'error',
  LOGIN: 'info',
  EXPORT: 'info',
  ONLINE: 'success',
  OFFLINE: 'default',
  SHARE_VIEW: 'info',
  SHARE_REVOKE: 'default',
  OTHER: 'default',
};

// 状态标签类型
function statusType(status: number): 'success' | 'warning' | 'error' {
  if (status >= 200 && status < 300) return 'success';
  if (status >= 400 && status < 500) return 'warning';
  return 'error';
}

const DATE_FMT = 'YYYY-MM-DD HH:mm:ss';

function fmt(ts: number) {
  return dayjs(ts).format(DATE_FMT);
}

async function loadData() {
  loading.value = true;
  try {
    const result = await operationLogApi.page(query);
    data.value = result.records ?? [];
    total.value = result.total ?? 0;
  } catch {
    // 错误由拦截器统一处理
  } finally {
    loading.value = false;
  }
}

function handleSearch() {
  if (dateRange.value) {
    query.startTime = fmt(dateRange.value[0]);
    query.endTime = fmt(dateRange.value[1]);
  } else {
    query.startTime = undefined;
    query.endTime = undefined;
  }
  query.page = 1;
  loadData();
}

function handleReset() {
  query.username = undefined;
  query.operType = undefined;
  query.keyword = undefined;
  query.startTime = undefined;
  query.endTime = undefined;
  query.page = 1;
  dateRange.value = null;
  loadData();
}

// 分页变化
function handlePageChange(page: number, size: number) {
  query.page = page;
  query.size = size;
  loadData();
}

const pagination = computed(() => ({
  page: query.page,
  pageSize: query.size,
  itemCount: total.value,
  showSizePicker: true,
  pageSizes: [10, 20, 50, 100],
  prefix: ({ itemCount }: { itemCount: number }) => `共 ${itemCount} 条`,
}));

// 详情抽屉
const detailVisible = ref(false);
const detailItem = ref<SysOperationLogDTO | null>(null);

function showDetail(item: SysOperationLogDTO) {
  detailItem.value = item;
  detailVisible.value = true;
}

// 清理日志
const clearVisible = ref(false);
const clearDateRange = ref<[number, number] | null>(null);

function showClearModal() {
  clearDateRange.value = null;
  clearVisible.value = true;
}

function handleClear() {
  if (!clearDateRange.value) {
    message.warning('请选择时间范围');
    return;
  }
  dialog.warning({
    title: '确认清理',
    content: `确认清理 ${fmt(clearDateRange.value[0])} 至 ${fmt(
      clearDateRange.value[1],
    )} 的操作日志？此操作不可撤销。`,
    positiveText: '确认清理',
    negativeText: '取消',
    async onPositiveClick() {
      try {
        const result = await operationLogApi.clear({
          startDate: fmt(clearDateRange.value![0]),
          endDate: fmt(clearDateRange.value![1]),
        });
        message.success(`已清理 ${result.cleaned} 条操作日志`);
        clearVisible.value = false;
        loadData();
      } catch {
        // 错误由拦截器处理
      }
    },
  });
}

// 导出
async function handleExport() {
  try {
    const list = await operationLogApi.export({
      username: query.username,
      operType: query.operType,
      keyword: query.keyword,
      startTime: query.startTime,
      endTime: query.endTime,
    });
    if (!list || list.length === 0) {
      message.warning('没有可导出的数据');
      return;
    }
    const { exportTable } = await import('#/utils/export');
    exportTable({
      filename: '操作日志',
      columns: [
        { title: '操作用户', dataIndex: 'username' },
        { title: '操作菜单', dataIndex: 'operPath' },
        {
          title: '操作类型',
          dataIndex: 'operType',
          formatter: (v: string) => operTypeText(v),
        },
        { title: '操作时间', dataIndex: 'operTime' },
        { title: 'IP', dataIndex: 'operIp' },
        { title: '响应状态', dataIndex: 'responseStatus' },
      ],
      data: list,
    });
    message.success(`已导出 ${list.length} 条操作日志`);
  } catch {
    // 错误由拦截器处理
  }
}

// 表格列定义
const columns = computed(() => [
  {
    title: '操作用户',
    key: 'username',
    width: 110,
    ellipsis: true,
    render: (record: SysOperationLogDTO) => record.username || record.operUser,
  },
  { title: '操作菜单', key: 'operPath', width: 160, ellipsis: true },
  {
    title: '操作类型',
    key: 'operType',
    width: 100,
    align: 'center' as const,
    render: (record: SysOperationLogDTO) =>
      h(
        NTag,
        { type: operTypeTypeMap[record.operType] ?? 'default', size: 'small' },
        () => operTypeText(record.operType),
      ),
  },
  { title: '操作时间', key: 'operTime', width: 170, align: 'center' as const },
  { title: 'IP', key: 'operIp', width: 130, ellipsis: true },
  {
    title: '状态',
    key: 'responseStatus',
    width: 80,
    align: 'center' as const,
    render: (record: SysOperationLogDTO) =>
      h(
        NTag,
        { type: statusType(record.responseStatus), size: 'small' },
        () => String(record.responseStatus),
      ),
  },
  {
    title: '操作',
    key: 'action',
    width: 90,
    align: 'center' as const,
    fixed: 'right' as const,
    render: (record: SysOperationLogDTO) =>
      h(
        NButton,
        {
          text: true,
          size: 'small',
          type: 'primary',
          onClick: () => showDetail(record),
        },
        {
          icon: () => h(EyeIcon),
          default: () => '详情',
        },
      ),
  },
]);

// 初始化（setup 顶层直接调用，避免 KeepAlive 下 onMounted 首次挂载时机问题）
loadData();

// 离开页面时关闭抽屉/弹窗，避免 KeepAlive 缓存残留状态
onDeactivated(() => {
  detailVisible.value = false;
  clearVisible.value = false;
});
</script>

<template>
  <div class="operation-log-page">
    <!-- 搜索栏 -->
    <div
      class="search-bar"
      style="
        margin-bottom: 16px;
        display: flex;
        gap: 12px;
        flex-wrap: wrap;
        align-items: center;
      "
    >
      <n-input
        v-model:value="query.username"
        placeholder="操作用户"
        clearable
        style="width: 160px"
        @keydown.enter="handleSearch"
      />
      <n-select
        v-model:value="query.operType"
        placeholder="操作类型"
        clearable
        style="width: 130px"
        :options="operTypeOptions"
      />
      <n-input
        v-model:value="query.keyword"
        placeholder="菜单名称关键词"
        clearable
        style="width: 180px"
        @keydown.enter="handleSearch"
      />
      <n-date-picker
        v-model:value="dateRange"
        type="datetimerange"
        clearable
        format="yyyy-MM-dd HH:mm:ss"
        style="width: 360px"
      />
      <n-button type="primary" @click="handleSearch">
        <template #icon><n-icon><SearchIcon /></n-icon></template>
        搜索
      </n-button>
      <n-button @click="handleReset">重置</n-button>

      <div style="flex: 1" />

      <n-button v-access="'log:delete'" type="error" @click="showClearModal">
        <template #icon><n-icon><DeleteIcon /></n-icon></template>
        清理日志
      </n-button>
      <n-button v-access="'log:export'" @click="handleExport">
        <template #icon><n-icon><DownloadIcon /></n-icon></template>
        导出
      </n-button>
    </div>

    <!-- 表格 -->
    <n-data-table
      :columns="columns"
      :data="data"
      :loading="loading"
      remote
      :pagination="pagination"
      :row-key="(row: SysOperationLogDTO) => row.id"
      size="medium"
      :scroll-x="1020"
      @update:page="(p: number) => handlePageChange(p, query.size)"
      @update:page-size="(s: number) => handlePageChange(1, s)"
    />

    <!-- 详情抽屉 -->
    <n-drawer v-model:show="detailVisible" :width="520" placement="right">
      <n-drawer-content title="操作日志详情" :native-scrollbar="true">
        <template v-if="detailItem">
          <n-descriptions :column="1" bordered size="small">
            <n-descriptions-item label="日志ID">{{ detailItem.id }}</n-descriptions-item>
            <n-descriptions-item label="操作用户">{{ detailItem.username || detailItem.operUser }}</n-descriptions-item>
            <n-descriptions-item label="操作菜单">{{ detailItem.operPath }}</n-descriptions-item>
            <n-descriptions-item label="操作类型">
              <n-tag :type="operTypeTypeMap[detailItem.operType] ?? 'default'" size="small">
                {{ operTypeText(detailItem.operType) }}
              </n-tag>
            </n-descriptions-item>
            <n-descriptions-item label="操作时间">{{ detailItem.operTime }}</n-descriptions-item>
            <n-descriptions-item label="请求方法">{{ detailItem.requestMethod }}</n-descriptions-item>
            <n-descriptions-item label="操作IP">{{ detailItem.operIp }}</n-descriptions-item>
            <n-descriptions-item label="响应状态">
              <n-tag :type="statusType(detailItem.responseStatus)" size="small">
                {{ detailItem.responseStatus }}
              </n-tag>
            </n-descriptions-item>
            <n-descriptions-item label="耗时">{{ detailItem.durationMs }} ms</n-descriptions-item>
            <n-descriptions-item label="User-Agent">{{ detailItem.userAgent || '-' }}</n-descriptions-item>
            <n-descriptions-item label="请求参数">
              <pre style="max-height: 300px; overflow: auto; white-space: pre-wrap; word-break: break-all; margin: 0">{{
                detailItem.operParam || '（无）'
              }}</pre>
            </n-descriptions-item>
            <n-descriptions-item label="创建时间">{{ detailItem.createdAt }}</n-descriptions-item>
          </n-descriptions>
        </template>
      </n-drawer-content>
    </n-drawer>

    <!-- 清理弹窗 -->
    <n-modal
      v-model:show="clearVisible"
      title="清理操作日志"
      preset="dialog"
      positive-text="确认清理"
      negative-text="取消"
      :positive-button-props="{ type: 'error' }"
      :style="{ width: '480px' }"
      :closable="true"
      :mask-closable="false"
      @positive-click="handleClear"
      @negative-click="() => (clearVisible = false)"
    >
      <n-form label-placement="top">
        <n-form-item label="选择时间范围">
          <n-date-picker
            v-model:value="clearDateRange"
            type="datetimerange"
            clearable
            format="yyyy-MM-dd HH:mm:ss"
            style="width: 100%"
          />
        </n-form-item>
        <n-alert type="warning" :show-icon="true">
          清理操作将物理删除指定时间范围内的所有日志，不可撤销。
        </n-alert>
      </n-form>
    </n-modal>
  </div>
</template>

<style scoped>
.operation-log-page {
  padding: 0;
}
.search-bar {
  padding: 12px 16px;
  border-radius: 6px;
}
</style>
