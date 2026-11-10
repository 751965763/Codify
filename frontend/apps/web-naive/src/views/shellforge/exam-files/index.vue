<script setup lang="ts">
defineOptions({ name: 'ExamFiles' });
import { computed, h, ref, resolveDirective, withDirectives } from 'vue';
import type { VNode } from 'vue';
import type { DataTableColumns } from 'naive-ui';
import { NButton, NSpace, NTag, useDialog, useMessage } from 'naive-ui';

import type { HostDTO } from '#/api/shellforge/host';
import {
  deleteEntry,
  downloadFile,
  listFileHosts,
  listFiles,
  mkdirFolder,
  renameEntry,
  uploadFile,
  type FileEntry,
} from '#/api/shellforge/file-manager';

const message = useMessage();
const dialog = useDialog();
// resolveDirective 必须在 setup 顶层调用，供列 render 内绑定权限
const accessDirective = resolveDirective('access');

// ===================== 主机 / 列表状态 =====================
const hosts = ref<HostDTO[]>([]);
const hostId = ref<number | null>(null);
const hostOptions = computed(() =>
  hosts.value.map((h) => ({
    label: `${h.name ?? h.ip} (${h.username}@${h.ip}:${h.port})`,
    value: h.id,
  })),
);

const currentPath = ref('/');
const rows = ref<FileEntry[]>([]);
const total = ref(0);
const current = ref(1);
const pageSize = ref(20);
const loading = ref(false);
const uploading = ref(false);
const sortBy = ref('name');
const sortOrder = ref<'asc' | 'desc'>('asc');
const fileInputRef = ref<HTMLInputElement | null>(null);

const sortOptions = [
  { label: '名称', value: 'name' },
  { label: '类型', value: 'type' },
  { label: '大小', value: 'size' },
  { label: '修改时间', value: 'lastModified' },
];

const pagination = computed(() => ({
  page: current.value,
  pageSize: pageSize.value,
  itemCount: total.value,
  showSizePicker: true,
  pageSizes: [20, 50, 100],
}));

// ===================== 加载 =====================
async function loadHosts() {
  try {
    const list = await listFileHosts();
    // 只展示启用的主机
    hosts.value = (list ?? []).filter((h) => h.enabled);
    if (hosts.value.length > 0 && hostId.value == null) {
      hostId.value = hosts.value[0]!.id;
      void loadFiles();
    }
  } catch {
    // 拦截器统一处理
  }
}

async function loadFiles() {
  if (hostId.value == null) {
    rows.value = [];
    total.value = 0;
    return;
  }
  loading.value = true;
  try {
    const res = await listFiles({
      hostId: hostId.value,
      path: currentPath.value,
      page: current.value,
      size: pageSize.value,
      sortBy: sortBy.value,
      sortOrder: sortOrder.value,
    });
    rows.value = res?.records ?? [];
    total.value = res?.total ?? 0;
  } catch {
    // 拦截器统一处理
  } finally {
    loading.value = false;
  }
}

function handlePageChange(page: number, size: number) {
  current.value = page;
  pageSize.value = size;
  void loadFiles();
}

function handlePageSizeChange(size: number) {
  handlePageChange(1, size);
}

function onHostChange() {
  current.value = 1;
  currentPath.value = '/';
  void loadFiles();
}

function changeSort() {
  current.value = 1;
  void loadFiles();
}

function toggleOrder() {
  sortOrder.value = sortOrder.value === 'asc' ? 'desc' : 'asc';
  changeSort();
}

// ===================== 路径导航 =====================
interface PathSegment {
  name: string;
  path: string;
}

const pathSegments = computed<PathSegment[]>(() => {
  const parts = currentPath.value.split('/').filter(Boolean);
  const segments: PathSegment[] = [];
  let acc = '';
  for (const part of parts) {
    acc += `/${part}`;
    segments.push({ name: part, path: acc });
  }
  return segments;
});

function goToPath(p: string) {
  currentPath.value = p;
  current.value = 1;
  void loadFiles();
}

function goUp() {
  if (currentPath.value === '/') return;
  const parts = currentPath.value.split('/').filter(Boolean);
  parts.pop();
  goToPath(parts.length > 0 ? `/${parts.join('/')}` : '/');
}

function enterDir(row: FileEntry) {
  if (row.type !== 'DIR') return;
  goToPath(row.path);
}

// ===================== 上传 =====================
function triggerUpload() {
  fileInputRef.value?.click();
}

async function onFileChange(e: Event) {
  const input = e.target as HTMLInputElement;
  try {
    const files = input.files;
    if (!files || files.length === 0) return;
    if (hostId.value == null) {
      message.warning('请先选择 SSH 主机');
      return;
    }
    uploading.value = true;
    // 后端一次接收一个 file，这里只取第一个
    const file = files[0]!;
    await uploadFile(hostId.value, currentPath.value, file);
    message.success('上传成功');
    void loadFiles();
  } catch {
    // 拦截器统一处理
  } finally {
    uploading.value = false;
    // 清空 value，允许重复选择同一个文件
    input.value = '';
  }
}

// ===================== 新建 / 重命名 弹窗 =====================
const formVisible = ref(false);
const formMode = ref<'mkdir' | 'rename'>('mkdir');
const formName = ref('');
const formTarget = ref<FileEntry | null>(null);
const submitting = ref(false);

function openMkdir() {
  formMode.value = 'mkdir';
  formName.value = '';
  formTarget.value = null;
  formVisible.value = true;
}

function openRename(row: FileEntry) {
  formMode.value = 'rename';
  formName.value = row.name;
  formTarget.value = row;
  formVisible.value = true;
}

async function submitForm() {
  if (submitting.value) return false;
  const name = (formName.value ?? '').trim();
  if (!name) {
    message.warning('请输入名称');
    return false;
  }
  if (name.includes('/')) {
    message.warning('名称不能包含路径分隔符 /');
    return false;
  }
  if (name === '.' || name === '..') {
    message.warning('名称不合法');
    return false;
  }
  if (hostId.value == null) {
    message.warning('请先选择 SSH 主机');
    return false;
  }
  submitting.value = true;
  try {
    if (formMode.value === 'mkdir') {
      await mkdirFolder({ hostId: hostId.value, path: currentPath.value, name });
    } else {
      if (!formTarget.value) return false;
      await renameEntry({ hostId: hostId.value, path: formTarget.value.path, name });
    }
    formVisible.value = false;
    message.success(formMode.value === 'mkdir' ? '已新建文件夹' : '已重命名');
    void loadFiles();
  } catch {
    // 拦截器统一处理
  } finally {
    submitting.value = false;
  }
  return false;
}

// ===================== 删除 / 下载 =====================
function handleDelete(row: FileEntry) {
  const hid = hostId.value;
  if (hid == null) return;
  dialog.warning({
    title: '确认删除',
    content:
      row.type === 'DIR'
        ? `确定要删除目录「${row.name}」吗？将递归删除该目录及其全部内容，此操作不可撤销。`
        : `确定要删除文件「${row.name}」吗？此操作不可撤销。`,
    positiveText: '删除',
    negativeText: '取消',
    onPositiveClick: async () => {
      await deleteEntry({ hostId: hid, path: row.path });
      message.success('已删除');
      void loadFiles();
    },
  });
}

async function handleDownload(row: FileEntry) {
  if (row.type === 'DIR' || hostId.value == null) return;
  try {
    await downloadFile(hostId.value, row.path, row.name);
  } catch (error: any) {
    message.error(error?.message ?? '下载失败');
  }
}

// ===================== 展示辅助 =====================
function formatSize(row: FileEntry): string {
  if (row.type === 'DIR') return '—';
  const bytes = row.size ?? 0;
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  if (bytes < 1024 * 1024 * 1024) {
    return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
  }
  return `${(bytes / (1024 * 1024 * 1024)).toFixed(1)} GB`;
}

function typeLabel(t: string): string {
  return t === 'DIR' ? '目录' : t === 'LINK' ? '链接' : '文件';
}

function typeTag(t: string): 'default' | 'info' | 'warning' {
  return t === 'DIR' ? 'warning' : t === 'LINK' ? 'info' : 'default';
}

// ===================== 表格列 =====================
const columns: DataTableColumns<FileEntry> = [
  {
    title: '名称',
    key: 'name',
    minWidth: 220,
    ellipsis: { tooltip: true },
    render: (row) =>
      row.type === 'DIR'
        ? h(
            NButton,
            {
              text: true,
              type: 'primary',
              size: 'small',
              onClick: () => enterDir(row),
            },
            () => row.name,
          )
        : (row.name ?? '—'),
  },
  {
    title: '类型',
    key: 'type',
    width: 90,
    align: 'center',
    render: (row) =>
      h(NTag, { size: 'small', type: typeTag(row.type), bordered: false }, () =>
        typeLabel(row.type),
      ),
  },
  {
    title: '大小',
    key: 'size',
    width: 110,
    align: 'right',
    render: (row) => formatSize(row),
  },
  {
    title: '修改时间',
    key: 'lastModified',
    width: 180,
    render: (row) => row.lastModified ?? '—',
  },
  {
    title: '权限',
    key: 'permissions',
    width: 130,
    render: (row) => row.permissions ?? '—',
  },
  {
    title: '操作',
    key: 'action',
    width: 200,
    fixed: 'right',
    align: 'center',
    render: (row) => {
      const buttons: VNode[] = [];
      if (row.type !== 'DIR') {
        buttons.push(
          withDirectives(
            h(
              NButton,
              {
                text: true,
                type: 'primary',
                size: 'small',
                onClick: () => handleDownload(row),
              },
              () => '下载',
            ),
            [[accessDirective!, 'exam:file:download']],
          ),
        );
      }
      buttons.push(
        withDirectives(
          h(
            NButton,
            { text: true, size: 'small', onClick: () => openRename(row) },
            () => '重命名',
          ),
          [[accessDirective!, 'exam:file:rename']],
        ),
      );
      buttons.push(
        withDirectives(
          h(
            NButton,
            {
              text: true,
              type: 'error',
              size: 'small',
              onClick: () => handleDelete(row),
            },
            () => '删除',
          ),
          [[accessDirective!, 'exam:file:delete']],
        ),
      );
      return h(NSpace, { size: 4, wrap: false }, () => buttons);
    },
  },
];

// 数据加载放在 setup 顶层，避免 KeepAlive 首挂时机坑
void loadHosts();
</script>

<template>
  <div class="p-4">
    <!-- 顶部工具卡：主机 / 路径 / 排序 / 操作 -->
    <div class="mb-4 rounded-md border border-gray-200 p-3 dark:border-gray-700">
      <div class="flex flex-wrap items-center gap-3">
        <h2 class="text-lg font-medium">远程文件管理</h2>
        <n-select
          v-model:value="hostId"
          :options="hostOptions"
          placeholder="请选择SSH主机"
          style="width: 300px"
          @update:value="onHostChange"
        />
      </div>

      <!-- 面包屑 + 返回上一级 -->
      <div class="mt-3 flex flex-wrap items-center gap-2">
        <n-button
          size="small"
          quaternary
          :disabled="currentPath === '/'"
          @click="goUp"
        >
          返回上一级
        </n-button>
        <div class="flex flex-wrap items-center gap-1">
          <n-button size="tiny" quaternary @click="goToPath('/')">/</n-button>
          <template v-for="(seg, i) in pathSegments" :key="seg.path">
            <span class="text-gray-400">/</span>
            <n-button
              size="tiny"
              quaternary
              :type="i === pathSegments.length - 1 ? 'primary' : 'default'"
              @click="goToPath(seg.path)"
            >
              {{ seg.name }}
            </n-button>
          </template>
        </div>
        <span class="ml-auto text-xs text-gray-500">当前路径：{{ currentPath }}</span>
      </div>

      <!-- 排序 + 写操作按钮 -->
      <div class="mt-3 flex flex-wrap items-center gap-2">
        <n-select
          v-model:value="sortBy"
          :options="sortOptions"
          style="width: 130px"
          @update:value="changeSort"
        />
        <n-button size="small" @click="toggleOrder">
          {{ sortOrder === 'asc' ? '升序 ↑' : '降序 ↓' }}
        </n-button>
        <n-button size="small" :loading="loading" @click="loadFiles">刷新</n-button>
        <n-button
          v-access="'exam:file:upload'"
          type="primary"
          size="small"
          :loading="uploading"
          @click="triggerUpload"
        >
          上传文件
        </n-button>
        <n-button v-access="'exam:file:mkdir'" size="small" @click="openMkdir">
          新建文件夹
        </n-button>
        <input
          ref="fileInputRef"
          type="file"
          style="display: none"
          @change="onFileChange"
        />
      </div>

      <div class="mt-3 text-xs text-gray-500">
        写操作仅允许在服务器配置的允许目录（默认 /home、/tmp、/opt/shellforge）下进行；浏览与下载不受此限制。
      </div>
    </div>

    <n-data-table
      :columns="columns"
      :data="rows"
      :loading="loading"
      :row-key="(row: FileEntry) => row.path"
      :scroll-x="1000"
      remote
      :pagination="pagination"
      @update:page="(p: number) => handlePageChange(p, pageSize)"
      @update:page-size="handlePageSizeChange"
    />

    <!-- 新建文件夹 / 重命名 输入弹窗（用普通 div 规避 n-form-item 多子节点并排） -->
    <n-modal
      v-model:show="formVisible"
      :title="formMode === 'mkdir' ? '新建文件夹' : '重命名'"
      preset="dialog"
      positive-text="确定"
      negative-text="取消"
      :positive-button-props="{ loading: submitting, type: 'primary' }"
      :style="{ width: '480px' }"
      :mask-closable="false"
      @positive-click="submitForm"
      @negative-click="() => (formVisible = false)"
    >
      <div class="w-full">
        <div class="mb-1 text-sm">名称</div>
        <n-input
          v-model:value="formName"
          placeholder="请输入名称（不能包含 /）"
          :maxlength="255"
          clearable
          @keydown.enter="submitForm"
        />
        <div class="mt-1 text-xs text-gray-500">
          名称只能是单个文件或目录名，不能包含路径分隔符 / ，也不能是 . 或 ..
        </div>
      </div>
    </n-modal>
  </div>
</template>
