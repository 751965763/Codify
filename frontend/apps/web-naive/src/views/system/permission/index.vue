<script setup lang="ts">
defineOptions({ name: 'SystemPermission' });
/**
 * 权限管理页（V8 改造）。
 *
 * <p>V8 变更：左侧改为 sys_menu 模块→菜单树（只读选择），
 * 仅菜单节点可选；右侧按菜单维度展示按钮权限列表。
 * 保留搜索、导出功能。
 */
import { computed, h, reactive, ref, resolveDirective, withDirectives } from 'vue';
import type { FormInst } from 'naive-ui';
import { NButton, NIcon, NSpace, NTag, NTooltip, useDialog, useMessage } from 'naive-ui';
const message = useMessage();
const dialog = useDialog();
import { exportTable } from '#/utils/export';
import dayjs from 'dayjs';
import { getMenuTree } from '#/api/system/menu';
import type { SysMenuDTO } from '#/api/system/menu';
import {
  createPermission,
  deletePermission,
  listPermissions,
  listPermissionsByMenuId,
  pagePermissions,
  updatePermission,
  PERMISSION_TYPE_OPTIONS,
} from '#/api/system/permission';
import type {
  PermissionCreateRequest,
  PermissionDTO,
  PermissionUpdateRequest,
} from '#/api/system/permission';
import {
  AddIcon,
  DeleteIcon,
  DownloadIcon,
  EditIcon,
  FolderIcon,
  MenuIcon,
  SearchIcon,
} from '../../codify/icons';

const accessDirective = resolveDirective('access');

// ---- 状态 ----
const loading = ref(false);
const keyword = ref('');

// 左侧菜单树
const menuTreeData = ref<any[]>([]);
const menuLoading = ref(false);
const selectedMenuId = ref<number | null>(null);
const selectedMenuName = ref('');
const selectedKeys = ref<string[]>([]);

// 右侧按钮权限表格
const data = ref<PermissionDTO[]>([]);
const total = ref(0);
const current = ref(1);
const pageSize = ref(20);

const statusOptions = [
  { label: '启用', value: 1 },
  { label: '禁用', value: 0 },
];

const pagination = computed(() => {
  if (selectedMenuId.value) return false;
  return {
    page: current.value,
    pageSize: pageSize.value,
    itemCount: total.value,
    showSizePicker: true,
    pageSizes: [10, 20, 50, 100],
    prefix: ({ itemCount }: { itemCount: number }) => `共 ${itemCount} 条`,
  };
});

// ---- 将 SysMenuDTO 转为 n-tree 节点（仅菜单节点可选） ----
function toMenuTreeNode(item: SysMenuDTO): any {
  const isModule = item.parentId === 0 || item.parentId === null;
  return {
    key: String(item.id),
    label: isModule ? (item.moduleName || '未命名模块') : (item.menuName || '未命名菜单'),
    isModule,
    selectable: !isModule, // 只有菜单节点可选
    disabled: isModule, // 模块节点不可选
    raw: item,
    children: (item.children ?? []).map(toMenuTreeNode),
  };
}

// ---- 加载左侧菜单树 ----
async function loadMenuTree() {
  menuLoading.value = true;
  try {
    const list = await getMenuTree();
    menuTreeData.value = (list ?? []).map(toMenuTreeNode);
  } catch {
    menuTreeData.value = [];
  } finally {
    menuLoading.value = false;
  }
}

// ---- n-tree 自定义渲染：前缀图标 ----
function renderMenuPrefix({ option }: { option: any }) {
  return h(NIcon, null, () => h(option.isModule ? FolderIcon : MenuIcon));
}

// ---- n-tree 自定义渲染：标签（含模块/菜单标识） ----
function renderMenuLabel({ option }: { option: any }) {
  return h('span', { class: 'flex items-center gap-1' }, () => [
    h(
      NTag,
      {
        type: option.isModule ? 'info' : 'default',
        color: option.isModule ? undefined : { color: 'rgba(168,85,247,0.1)', textColor: '#9333ea' },
        style: 'margin-right: 0',
      },
      () => (option.isModule ? '模块' : '菜单'),
    ),
    h('span', { class: 'truncate' }, () => option.label),
  ]);
}

// ---- 树节点选中 ----
function handleMenuSelect(keys: Array<string | number>, _options: any[], meta: any) {
  selectedKeys.value = keys.map(String);
  const node = meta?.node;
  if (!node || node.isModule) {
    // 模块节点不可选中
    selectedMenuId.value = null;
    selectedMenuName.value = '';
    data.value = [];
    total.value = 0;
    return;
  }
  selectedMenuId.value = Number(node.key);
  selectedMenuName.value = node.raw?.menuName || node.label;
  current.value = 1;
  loadPermissions();
}

// ---- 加载按钮权限列表 ----
async function loadPermissions() {
  loading.value = true;
  try {
    if (selectedMenuId.value) {
      // 按菜单查询
      const list = await listPermissionsByMenuId(selectedMenuId.value);
      data.value = list ?? [];
      total.value = (list ?? []).length;
    } else {
      // 无选中菜单时，走分页查询
      const res = await pagePermissions({
        keyword: keyword.value || undefined,
        current: current.value,
        size: pageSize.value,
      });
      data.value = res?.records ?? [];
      total.value = res?.total ?? 0;
    }
  } catch {
    // 错误由拦截器统一处理
  } finally {
    loading.value = false;
  }
}

function handlePageChange(page: number, size: number) {
  current.value = page;
  pageSize.value = size;
  loadPermissions();
}

function handleSearch() {
  current.value = 1;
  if (selectedMenuId.value) {
    // 选中菜单时，在前端过滤
    loadPermissions();
  } else {
    loadPermissions();
  }
}

// ---- 过滤后的数据（选中菜单时前端搜索过滤） ----
const filteredData = computed(() => {
  if (!selectedMenuId.value || !keyword.value) return data.value;
  const kw = keyword.value.toLowerCase();
  return data.value.filter(
    (p) =>
      p.name?.toLowerCase().includes(kw) ||
      p.code?.toLowerCase().includes(kw),
  );
});

// ---- 新增 / 编辑按钮权限 ----
const formVisible = ref(false);
const editingId = ref<number | null>(null);
const submitting = ref(false);
const formRef = ref<FormInst | null>(null);
const formState = reactive<PermissionCreateRequest & { id?: number }>({
  id: undefined,
  code: '',
  name: '',
  type: 'BUTTON',
  menuId: 0,
  sort: 0,
  status: 1,
});

function resetForm() {
  Object.assign(formState, {
    id: undefined,
    code: '',
    name: '',
    type: 'BUTTON',
    menuId: selectedMenuId.value ?? 0,
    sort: 0,
    status: 1,
  });
  formRef.value?.restoreValidation();
}

function openCreate() {
  if (!selectedMenuId.value) {
    message.warning('请先在左侧选择一个菜单节点');
    return;
  }
  editingId.value = null;
  resetForm();
  formVisible.value = true;
}

function openEdit(record: PermissionDTO) {
  editingId.value = record.id;
  Object.assign(formState, {
    id: record.id,
    code: record.code,
    name: record.name,
    type: record.type || 'BUTTON',
    menuId: record.menuId,
    sort: record.sort ?? 0,
    status: record.status ?? 1,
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
      const payload: PermissionUpdateRequest = {
        code: formState.code,
        name: formState.name,
        sort: formState.sort,
        status: formState.status,
      };
      await updatePermission(editingId.value, payload);
      message.success('已更新');
    } else {
      const payload: PermissionCreateRequest = {
        code: formState.code,
        name: formState.name,
        type: formState.type,
        menuId: formState.menuId,
        sort: formState.sort,
        status: formState.status,
      };
      await createPermission(payload);
      message.success('已创建');
    }
    formVisible.value = false;
    loadPermissions();
  } catch {
    return false;
  } finally {
    submitting.value = false;
  }
  return false;
}

// ---- 删除 ----
function handleDelete(record: PermissionDTO) {
  dialog.warning({
    title: '确认删除',
    content: `确定要删除按钮权限「${record.name}」(${record.code}) 吗？已分配此权限的角色将失去该权限。`,
    positiveText: '删除',
    negativeText: '取消',
    async onPositiveClick() {
      await deletePermission(record.id);
      message.success('已删除');
      loadPermissions();
    },
  });
}

// ---- 导出 ----
async function handleExport() {
  try {
    const rows =
      selectedMenuId.value
        ? data.value
        : ((await listPermissions()) ?? []);
    exportTable<PermissionDTO>({
      filename: `权限列表_${dayjs().format('YYYYMMDD')}`,
      columns: [
        { title: '权限名称', dataIndex: 'name' },
        { title: '权限编码', dataIndex: 'code' },
        { title: '所属菜单', dataIndex: 'menuName', formatter: (v) => v || '' },
        { title: '排序', dataIndex: 'sort' },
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

// ---- 表格列定义 ----
const columns = [
  {
    title: '权限名称',
    dataIndex: 'name',
    key: 'name',
    width: 150,
    ellipsis: true,
  },
  {
    title: '权限编码',
    dataIndex: 'code',
    key: 'code',
    width: 180,
    ellipsis: true,
  },
  {
    title: '类型',
    dataIndex: 'type',
    key: 'type',
    width: 90,
    align: 'center' as const,
    render: (row: PermissionDTO) =>
      h(
        NTag,
        { type: row.type === 'MENU' ? 'info' : 'default', size: 'small' },
        () => (row.type === 'MENU' ? '菜单' : '按钮'),
      ),
  },
  {
    title: '排序',
    dataIndex: 'sort',
    key: 'sort',
    width: 80,
    align: 'center' as const,
  },
  {
    title: '状态',
    dataIndex: 'status',
    key: 'status',
    width: 90,
    align: 'center' as const,
    render: (row: PermissionDTO) =>
      h(
        NTag,
        { type: row.status === 1 ? 'success' : 'error' },
        () => (row.status === 1 ? '启用' : '禁用'),
      ),
  },
  {
    title: '操作',
    key: 'action',
    width: 160,
    fixed: 'right' as const,
    render: (row: PermissionDTO) =>
      h(NSpace, null, () => [
        h(
          NTooltip,
          { trigger: 'hover' },
          {
            trigger: () =>
              withDirectives(
                h(
                  NButton,
                  { text: true, type: 'primary', size: 'small', onClick: () => openEdit(row) },
                  () => h(NIcon, null, () => h(EditIcon)),
                ),
                [[accessDirective!, 'permission:update']],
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
                  { text: true, type: 'error', size: 'small', onClick: () => handleDelete(row) },
                  () => h(NIcon, null, () => h(DeleteIcon)),
                ),
                [[accessDirective!, 'permission:delete']],
              ),
            default: () => '删除',
          },
        ),
      ]),
  },
];

// 初始化：setup 顶层直接加载左侧菜单树（对齐章节页约定，
// 避免 KeepAlive 下 onMounted 首次挂载时机问题导致树为空、新增按钮一直禁用）
loadMenuTree();
</script>

<template>
  <div class="flex h-full gap-4 p-4">
    <!-- ==================== 左侧：菜单树（只读选择） ==================== -->
    <div class="flex w-72 flex-col rounded border border-gray-200">
      <div class="flex items-center border-b border-gray-200 px-3 py-2">
        <span class="font-medium">菜单列表</span>
        <span class="ml-1 text-xs text-gray-400">（点击菜单节点查看权限）</span>
      </div>
      <n-spin :show="menuLoading" class="flex-1 overflow-auto px-2 py-2">
        <n-tree
          v-if="menuTreeData.length"
          :data="menuTreeData"
          :selected-keys="selectedKeys"
          :render-prefix="renderMenuPrefix"
          :render-label="renderMenuLabel"
          default-expand-all
          block-line
          expand-on-click
          selectable
          @update:selected-keys="handleMenuSelect"
        />
        <n-empty v-else description="暂无菜单数据" />
      </n-spin>
    </div>

    <!-- ==================== 右侧：按钮权限管理 ==================== -->
    <div class="flex flex-1 flex-col overflow-hidden">
      <!-- 标题栏 -->
      <div class="mb-4 flex items-center justify-between">
        <div class="flex items-center gap-2">
          <span class="text-lg font-medium">
            {{ selectedMenuName ? `${selectedMenuName} - 权限列表` : '权限列表' }}
          </span>
          <n-tag
            v-if="selectedMenuName"
            :color="{ color: 'rgba(168,85,247,0.1)', textColor: '#9333ea' }"
          >
            {{ total }} 个权限
          </n-tag>
        </div>
      </div>

      <!-- 搜索 + 操作栏 -->
      <div class="mb-4 flex items-center justify-between">
        <n-space>
          <n-input
            v-model:value="keyword"
            placeholder="按名称 / 编码搜索"
            clearable
            style="width: 240px"
            @keydown.enter="handleSearch"
          >
            <template #prefix><n-icon><SearchIcon /></n-icon></template>
          </n-input>
          <n-button @click="handleSearch">搜索</n-button>
          <n-button
            v-access="'permission:add'"
            type="primary"
            :disabled="!selectedMenuId"
            @click="openCreate"
          >
            <template #icon><n-icon><AddIcon /></n-icon></template>
            新增权限
          </n-button>
        </n-space>
        <n-button v-access="'permission:export'" @click="handleExport">
          <template #icon><n-icon><DownloadIcon /></n-icon></template>
          导出
        </n-button>
      </div>

      <!-- 按钮权限表格 -->
      <n-data-table
        :columns="columns"
        :data="selectedMenuId ? filteredData : data"
        :loading="loading"
        :row-key="(row: PermissionDTO) => row.id"
        :scroll-x="800"
        class="flex-1"
        remote
        :pagination="pagination"
        @update:page="(p: number) => handlePageChange(p, pageSize)"
        @update:page-size="(s: number) => handlePageChange(1, s)"
      >
        <!-- 空状态：未选择菜单时提示 -->
        <template #empty>
          <span v-if="!selectedMenuId">请在左侧选择一个菜单节点以查看其权限</span>
          <span v-else>暂无权限</span>
        </template>
      </n-data-table>
    </div>

    <!-- ==================== 新增/编辑按钮权限弹窗 ==================== -->
    <n-modal
      v-model:show="formVisible"
      :title="editingId ? '编辑权限' : '新增权限'"
      preset="dialog"
      positive-text="确定"
      negative-text="取消"
      :positive-button-props="{ loading: submitting, type: 'primary' }"
      :style="{ width: '480px' }"

      :closable="true"
      :mask-closable="false"
      @positive-click="handleSubmit"
      @negative-click="() => (formVisible = false)"
    >
      <n-form ref="formRef" :model="formState" label-placement="top">
        <n-form-item label="所属菜单" path="menuName">
          <n-input
            :value="selectedMenuName"
            disabled
            placeholder="由左侧选中菜单自动填入"
          />
        </n-form-item>
        <!-- 隐藏的 menuId 字段 -->
        <n-form-item path="menuId" style="display: none">
          <input type="hidden" :value="formState.menuId" />
        </n-form-item>
        <n-form-item
          label="权限名称"
          path="name"
          :rule="{ required: true, message: '请输入权限名称' }"
        >
          <n-input v-model:value="formState.name" placeholder="如：新增用户" />
        </n-form-item>
        <n-form-item
          label="权限编码"
          path="code"
          :rule="{ required: true, message: '请输入权限编码' }"
        >
          <n-input
            v-model:value="formState.code"
            placeholder="如 user:add 或 menu:35"
          />
        </n-form-item>
        <n-form-item label="权限类型" path="type">
          <n-radio-group v-model:value="formState.type">
            <n-radio-button
              v-for="opt in PERMISSION_TYPE_OPTIONS"
              :key="opt.value"
              :value="opt.value"
            >
              {{ opt.label }}
            </n-radio-button>
          </n-radio-group>
        </n-form-item>
        <n-form-item label="排序" path="sort">
          <n-input-number
            v-model:value="formState.sort"
            :min="0"
            style="width: 100%"
          />
        </n-form-item>
        <n-form-item label="状态" path="status">
          <n-select v-model:value="formState.status" :options="statusOptions" />
        </n-form-item>
      </n-form>
    </n-modal>
  </div>
</template>
