<script setup lang="ts">
defineOptions({ name: 'ExamFiles' });
import type { Component, VNode } from 'vue';
import { computed, h, ref, resolveDirective, withDirectives } from 'vue';
import type { DataTableColumns } from 'naive-ui';
import {
  NButton,
  NEmpty,
  NIcon,
  NSpace,
  NSwitch,
  NTag,
  NTooltip,
  useDialog,
  useMessage,
} from 'naive-ui';

import {
  deleteDeployEntry,
  downloadDeployFile,
  listDeployFiles,
  mkdirDeployFolder,
  renameDeployEntry,
  uploadDeployFile,
  type FileEntry,
} from '#/api/codify/deploy-files';

import PageHeader from '../components/PageHeader.vue';
import {
  AddIcon,
  ChevronDownIcon,
  ChevronRightIcon,
  ChevronUpIcon,
  DeleteIcon,
  DownloadIcon,
  EditIcon,
  FileIcon,
  FolderIcon,
  RefreshIcon,
  UploadIcon,
} from '../icons';

const message = useMessage();
const dialog = useDialog();
// resolveDirective 必须在 setup 顶层调用，供列 render 内绑定权限
const resolvedAccessDirective = resolveDirective('access');
if (!resolvedAccessDirective) {
  throw new Error('access 指令未注册');
}
const accessDirective = resolvedAccessDirective;

// ===================== 列表状态 =====================
const currentPath = ref('/');
const rows = ref<FileEntry[]>([]);
const total = ref(0);
const current = ref(1);
const pageSize = ref(20);
const loading = ref(false);
const uploading = ref(false);
const sortBy = ref('name');
const sortOrder = ref<'asc' | 'desc'>('asc');
const showHidden = ref(false);
const fileInputRef = ref<HTMLInputElement | null>(null);

const sortOptions = [
  { label: '按名称', value: 'name' },
  { label: '按类型', value: 'type' },
  { label: '按大小', value: 'size' },
  { label: '按修改时间', value: 'lastModified' },
];

/** 默认隐藏 .env、.git 等点开头的运维文件，避免误删且减少干扰 */
const visibleRows = computed(() =>
  showHidden.value ? rows.value : rows.value.filter((row) => !row.name?.startsWith('.')),
);

const hiddenCount = computed(() => rows.value.length - visibleRows.value.length);

const pagination = computed(() => ({
  page: current.value,
  pageSize: pageSize.value,
  itemCount: total.value,
  showSizePicker: true,
  pageSizes: [20, 50, 100],
}));

// ===================== 加载 =====================
async function loadFiles() {
  loading.value = true;
  try {
    const res = await listDeployFiles({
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
    uploading.value = true;
    // 后端一次接收一个 file，这里只取第一个
    const file = files[0]!;
    await uploadDeployFile(currentPath.value, file);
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
  submitting.value = true;
  try {
    if (formMode.value === 'mkdir') {
      await mkdirDeployFolder({ path: currentPath.value, name });
    } else {
      if (!formTarget.value) return false;
      await renameDeployEntry({ path: formTarget.value.path, name });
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
  dialog.warning({
    title: '确认删除',
    content:
      row.type === 'DIR'
        ? `确定要删除目录「${row.name}」吗？将递归删除该目录及其全部内容，此操作不可撤销。`
        : `确定要删除文件「${row.name}」吗？此操作不可撤销。`,
    positiveText: '删除',
    negativeText: '取消',
    onPositiveClick: async () => {
      await deleteDeployEntry({ path: row.path });
      message.success('已删除');
      void loadFiles();
    },
  });
}

async function handleDownload(row: FileEntry) {
  if (row.type === 'DIR') return;
  try {
    await downloadDeployFile(row.path, row.name);
  } catch (error) {
    message.error(error instanceof Error ? error.message : '下载失败');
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

/** 图标操作按钮 + 悬浮提示，权限通过指令绑定，与其它页面保持一致 */
function renderAction(options: {
  icon: Component;
  onClick: () => void;
  permission: string;
  tip: string;
  type?: 'default' | 'error' | 'primary';
}): VNode {
  return h(
    NTooltip,
    { trigger: 'hover' },
    {
      trigger: () =>
        withDirectives(
          h(
            NButton,
            {
              circle: true,
              quaternary: true,
              size: 'small',
              type: options.type ?? 'default',
              onClick: options.onClick,
            },
            () => h(NIcon, { size: 15 }, () => h(options.icon)),
          ),
          [[accessDirective, options.permission]],
        ),
      default: () => options.tip,
    },
  );
}

// ===================== 表格列 =====================
const columns: DataTableColumns<FileEntry> = [
  {
    title: '名称',
    key: 'name',
    minWidth: 240,
    ellipsis: { tooltip: true },
    render: (row) => {
      const isDir = row.type === 'DIR';
      const icon = h(
        NIcon,
        { size: 16, class: isDir ? 'text-amber-500' : 'text-gray-400' },
        () => h(isDir ? FolderIcon : FileIcon),
      );
      const name: VNode = isDir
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
        : h('span', null, row.name ?? '—');
      return h('div', { class: 'flex min-w-0 items-center gap-2' }, [icon, name]);
    },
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
    width: 100,
    align: 'right',
    render: (row) => formatSize(row),
  },
  {
    title: '修改时间',
    key: 'lastModified',
    width: 170,
    render: (row) => row.lastModified ?? '—',
  },
  {
    title: '权限',
    key: 'permissions',
    width: 110,
    render: (row) => row.permissions ?? '—',
  },
  {
    title: '操作',
    key: 'action',
    width: 150,
    fixed: 'right',
    align: 'center',
    render: (row) => {
      const buttons: VNode[] = [];
      if (row.type !== 'DIR') {
        buttons.push(
          renderAction({
            icon: DownloadIcon,
            tip: '下载',
            type: 'primary',
            permission: 'exam:file:download',
            onClick: () => handleDownload(row),
          }),
        );
      }
      buttons.push(
        renderAction({
          icon: EditIcon,
          tip: '重命名',
          permission: 'exam:file:rename',
          onClick: () => openRename(row),
        }),
        renderAction({
          icon: DeleteIcon,
          tip: '删除',
          type: 'error',
          permission: 'exam:file:delete',
          onClick: () => handleDelete(row),
        }),
      );
      return h(NSpace, { size: 4, wrap: false }, () => buttons);
    },
  },
];

// 数据加载放在 setup 顶层，避免 KeepAlive 首挂时机坑
void loadFiles();
</script>

<template>
  <div class="p-4">
    <PageHeader
      title="文件管理"
      description="管理课程部署目录中的文件与子目录，点目录名可进入下一级"
    >
      <template #extra>
        <n-button
          v-access="'exam:file:upload'"
          type="primary"
          :loading="uploading"
          @click="triggerUpload"
        >
          <template #icon><n-icon><UploadIcon /></n-icon></template>
          上传文件
        </n-button>
        <n-button v-access="'exam:file:mkdir'" @click="openMkdir">
          <template #icon><n-icon><AddIcon /></n-icon></template>
          新建文件夹
        </n-button>
      </template>
    </PageHeader>

    <!-- 路径 + 排序 + 刷新 -->
    <div
      class="mb-4 flex flex-wrap items-center gap-2 rounded-lg border border-gray-200 px-3 py-2 dark:border-gray-700"
    >
      <n-tooltip trigger="hover">
        <template #trigger>
          <n-button
            circle
            quaternary
            size="small"
            :disabled="currentPath === '/'"
            aria-label="返回上一级"
            @click="goUp"
          >
            <template #icon><n-icon><ChevronUpIcon /></n-icon></template>
          </n-button>
        </template>
        返回上一级
      </n-tooltip>

      <div class="flex min-w-0 flex-wrap items-center gap-1">
        <n-button
          size="tiny"
          quaternary
          :type="pathSegments.length === 0 ? 'primary' : 'default'"
          @click="goToPath('/')"
        >
          根目录
        </n-button>
        <template v-for="(seg, i) in pathSegments" :key="seg.path">
          <n-icon size="14" class="text-gray-400">
            <ChevronRightIcon />
          </n-icon>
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

      <div class="ml-auto flex flex-wrap items-center gap-2">
        <div class="flex items-center gap-1.5">
          <n-switch v-model:value="showHidden" size="small" />
          <span class="text-xs text-gray-500">显示隐藏文件</span>
        </div>
        <n-select
          v-model:value="sortBy"
          :options="sortOptions"
          size="small"
          style="width: 118px"
          @update:value="changeSort"
        />
        <n-tooltip trigger="hover">
          <template #trigger>
            <n-button circle quaternary size="small" @click="toggleOrder">
              <template #icon>
                <n-icon>
                  <ChevronUpIcon v-if="sortOrder === 'asc'" />
                  <ChevronDownIcon v-else />
                </n-icon>
              </template>
            </n-button>
          </template>
          {{ sortOrder === 'asc' ? '当前升序，点击切换为降序' : '当前降序，点击切换为升序' }}
        </n-tooltip>
        <n-tooltip trigger="hover">
          <template #trigger>
            <n-button
              circle
              quaternary
              size="small"
              :loading="loading"
              aria-label="刷新"
              @click="loadFiles"
            >
              <template #icon><n-icon><RefreshIcon /></n-icon></template>
            </n-button>
          </template>
          刷新
        </n-tooltip>
      </div>
      <input
        ref="fileInputRef"
        type="file"
        style="display: none"
        @change="onFileChange"
      />
    </div>

    <p v-if="hiddenCount > 0" class="mb-2 text-xs text-gray-500">
      已隐藏 {{ hiddenCount }} 个隐藏条目，打开「显示隐藏文件」可查看。
    </p>

    <n-data-table
      :columns="columns"
      :data="visibleRows"
      :loading="loading"
      :row-key="(row: FileEntry) => row.path"
      :scroll-x="820"
      remote
      :pagination="pagination"
      @update:page="(p: number) => handlePageChange(p, pageSize)"
      @update:page-size="handlePageSizeChange"
    >
      <template #empty>
        <n-empty
          :description="
            hiddenCount > 0 ? '该目录只有隐藏文件，可打开「显示隐藏文件」' : '当前目录为空'
          "
          class="py-10"
        />
      </template>
    </n-data-table>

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