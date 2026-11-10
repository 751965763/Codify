<script setup lang="ts">
/**
 * 角色管理页（重构版）。
 *
 * <p>职责分离：
 * - index.vue         列表查询 + 搜索 + 分页 + 删除
 * - RoleFormModal.vue 新增 / 编辑表单弹窗
 * - RolePermModal.vue 权限分配弹窗
 *
 * 通信约定：子组件通过 v-model:open 控制显隐，@saved 通知刷新。
 */
defineOptions({ name: 'SystemRole' });
import { computed, h, ref, resolveDirective, withDirectives } from 'vue';
import type { DataTableColumns } from 'naive-ui';
import { NButton, NIcon, NTooltip, NSpace, NTag, useDialog, useMessage } from 'naive-ui';
import { deleteRole, pageRoles } from '#/api/system/role';
import type { RoleDTO } from '#/api/system/role';
import RoleFormModal from './RoleFormModal.vue';
import RolePermModal from './RolePermModal.vue';
import { EditIcon, DeleteIcon, KeyIcon } from '../../shellforge/icons';

const message = useMessage();
const dialog = useDialog();
const accessDirective = resolveDirective('access');

// ===================== 列表查询 =====================
const loading = ref(false);
const keyword = ref('');
const data = ref<RoleDTO[]>([]);
const total = ref(0);
const current = ref(1);
const pageSize = ref(20);

async function loadRoles() {
  loading.value = true;
  try {
    const res = await pageRoles({
      keyword: keyword.value || undefined,
      current: current.value,
      size: pageSize.value,
    });
    data.value = res?.records ?? [];
    total.value = res?.total ?? 0;
  } catch {
    // 错误提示由 request 拦截器统一处理
  } finally {
    loading.value = false;
  }
}

function handlePageChange(page: number, size: number) {
  current.value = page;
  pageSize.value = size;
  loadRoles();
}

function handleSearch() {
  current.value = 1;
  loadRoles();
}

const pagination = computed(() => ({
  page: current.value,
  pageSize: pageSize.value,
  itemCount: total.value,
  showSizePicker: true,
  pageSizes: [10, 20, 30, 40, 50],
  prefix: ({ itemCount }: { itemCount: number }) => `共 ${itemCount} 条`,
}));

// ===================== 弹窗控制 =====================
const formVisible = ref(false);
const editingRole = ref<RoleDTO | null>(null);
const permVisible = ref(false);
const permRole = ref<RoleDTO | null>(null);

function openCreate() {
  editingRole.value = null;
  formVisible.value = true;
}

function openEdit(row: RoleDTO) {
  editingRole.value = row;
  formVisible.value = true;
}

function openAssignPerm(row: RoleDTO) {
  permRole.value = row;
  permVisible.value = true;
}

function handleDelete(row: RoleDTO) {
  dialog.warning({
    title: '确认删除',
    content: `确定删除「${row.name}」吗？`,
    positiveText: '删除',
    negativeText: '取消',
    async onPositiveClick() {
      await deleteRole(row.id);
      message.success('已删除');
      loadRoles();
    },
  });
}

// ===================== 表格列 =====================
const columns = computed<DataTableColumns<RoleDTO>>(() => [
  { title: '名称', key: 'name', width: 140, ellipsis: true },
  { title: '编码', key: 'code', width: 130, ellipsis: true },
  { title: '描述', key: 'description', ellipsis: true },
  {
    title: '状态',
    key: 'status',
    width: 90,
    align: 'center',
    render: (row: RoleDTO) =>
      h(
        NTag,
        { type: row.status === 1 ? 'success' : 'error' },
        () => (row.status === 1 ? '启用' : '禁用'),
      ),
  },
  {
    title: '权限数',
    key: 'permCount',
    width: 90,
    align: 'center',
    render: (row: RoleDTO) => (row.permissionIds || []).length,
  },
  {
    title: '操作',
    key: 'actions',
    width: 240,
    align: 'center',
    fixed: 'right',
    render: (row) =>
      h(NSpace, { justify: 'center' }, () => [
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
                [[accessDirective!, 'role:update']],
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
                [[accessDirective!, 'role:delete']],
              ),
            default: () => '删除',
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
                  { text: true, type: 'primary', size: 'small', onClick: () => openAssignPerm(row) },
                  () => h(NIcon, null, () => h(KeyIcon)),
                ),
                [[accessDirective!, 'role:assign']],
              ),
            default: () => '分配权限',
          },
        ),
      ]),
  },
]);

// 初始化：setup 顶层直接加载（对齐章节页约定，避免 KeepAlive 下 onMounted 时机问题）
loadRoles();
</script>

<template>
  <div class="p-4">
    <!-- 搜索行 -->
    <div class="mb-4 flex flex-wrap items-center gap-3">
      <n-input
        v-model:value="keyword"
        placeholder="按名称 / 编码搜索"
        clearable
        style="width: 240px"
        @keydown.enter="handleSearch"
      />
      <n-button v-access="'role:list'"  @click="handleSearch">
        搜索
      </n-button>
      <n-button v-access="'role:add'"  type="primary" @click="openCreate">新增角色</n-button>
    </div>

    <!-- 查询结果列表（含操作列） -->
    <n-data-table
      :columns="columns"
      :data="data"
      :loading="loading"
      :row-key="(row: RoleDTO) => row.id"
      :bordered="false"
      size="small"
      remote
      :pagination="pagination"
      @update:page="(p: number) => handlePageChange(p, pageSize)"
      @update:page-size="(s: number) => handlePageChange(1, s)"
    />

    <!-- 新增 / 编辑角色弹窗 -->
    <RoleFormModal
      v-model:open="formVisible"
      :role="editingRole"
      @saved="loadRoles"
    />

    <!-- 权限分配弹窗 -->
    <RolePermModal
      v-model:open="permVisible"
      :role="permRole"
      @saved="loadRoles"
    />
  </div>
</template>
