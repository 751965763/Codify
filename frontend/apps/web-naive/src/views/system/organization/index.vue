<script setup lang="ts">
defineOptions({ name: 'SystemOrganization' });
import { computed, h, reactive, ref, resolveDirective, withDirectives } from 'vue';
import type { DataTableColumns, FormInst } from 'naive-ui';
import { NButton, NIcon, NTooltip, NSpace, NTag, useDialog, useMessage } from 'naive-ui';
import { createOrganization, deleteOrganization, pageOrganizations, updateOrganization } from '#/api/system/organization';
import type { OrganizationCreateRequest, OrganizationDTO, OrganizationUpdateRequest } from '#/api/system/organization';
import { EditIcon, DeleteIcon } from '../../codify/icons';

const message = useMessage();
const dialog = useDialog();
const accessDirective = resolveDirective('access');

const loading = ref(false);
const keyword = ref('');
const data = ref<OrganizationDTO[]>([]);
const total = ref(0);
const current = ref(1);
const pageSize = ref(20);

const statusOptions = [
  { label: '启用', value: 1 },
  { label: '禁用', value: 0 },
];

const pagination = computed(() => ({
  page: current.value,
  pageSize: pageSize.value,
  itemCount: total.value,
  showSizePicker: true,
  pageSizes: [10, 20, 50, 100],
  prefix: ({ itemCount }: { itemCount: number }) => `共 ${itemCount} 条`,
}));

async function loadOrganizations() {
  loading.value = true;
  try {
    const res = await pageOrganizations({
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
  loadOrganizations();
}

function handleSearch() {
  current.value = 1;
  loadOrganizations();
}

// ---- 新增（仅创建，不复用编辑） ----
const formVisible = ref(false);
const submitting = ref(false);
const formRef = ref<FormInst | null>(null);
const editingId = ref<number | null>(null);
const formState = reactive<OrganizationCreateRequest>({
  name: '',
  code: '',
  description: '',
  status: 1,
});

function resetForm() {
  Object.assign(formState, {
    name: '',
    code: '',
    description: '',
    status: 1,
  });
  formRef.value?.restoreValidation();
}

function openCreate() {
  editingId.value = null;
  resetForm();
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
    if (editingId.value != null) {
      const payload: OrganizationUpdateRequest = {
        name: formState.name,
        code: formState.code,
        description: formState.description || undefined,
        status: formState.status,
      };
      await updateOrganization(editingId.value, payload);
      message.success('已更新');
    } else {
      const payload: OrganizationCreateRequest = {
        name: formState.name,
        code: formState.code,
        description: formState.description || undefined,
        status: formState.status,
      };
      await createOrganization(payload);
      message.success('已创建');
    }
    formVisible.value = false;
    loadOrganizations();
  } catch {
    return false;
  } finally {
    submitting.value = false;
  }
  return false;
}

// ===================== 编辑 / 删除 =====================
function openEdit(row: OrganizationDTO) {
  editingId.value = row.id;
  Object.assign(formState, {
    name: row.name,
    code: row.code,
    description: row.description ?? '',
    status: row.status ?? 1,
  });
  formVisible.value = true;
}

function handleDelete(row: OrganizationDTO) {
  dialog.warning({
    title: '确认删除',
    content: `确定删除「${row.name}」吗？`,
    positiveText: '删除',
    negativeText: '取消',
    async onPositiveClick() {
      await deleteOrganization(row.id);
      message.success('已删除');
      loadOrganizations();
    },
  });
}

const columns: DataTableColumns<OrganizationDTO> = [
  { title: '名称', key: 'name', width: 140, ellipsis: true },
  { title: '编码', key: 'code', width: 130, ellipsis: true },
  { title: '描述', key: 'description', ellipsis: true },
  { title: '用户数', key: 'userCount', width: 90, align: 'center' },
  {
    title: '状态',
    key: 'status',
    width: 90,
    align: 'center',
    render: (row: OrganizationDTO) =>
      h(
        NTag,
        { type: row.status === 1 ? 'success' : 'error' },
        () => (row.status === 1 ? '启用' : '禁用'),
      ),
  },
  {
    title: '操作',
    key: 'actions',
    width: 150,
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
                [[accessDirective!, 'organization:update']],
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
                [[accessDirective!, 'organization:delete']],
              ),
            default: () => '删除',
          },
        ),
      ]),
  },
];

// 初始化：setup 顶层直接加载（对齐章节页约定，避免 KeepAlive 下 onMounted 时机问题）
loadOrganizations();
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
      <n-button v-access="'organization:list'"  @click="handleSearch">搜索</n-button>
      <n-button v-access="'organization:add'" type="primary" @click="openCreate">新增组织</n-button>
    </div>

    <!-- 查询结果列表（含操作列） -->
    <n-data-table
      :columns="columns"
      :data="data"
      :loading="loading"
      :row-key="(row: OrganizationDTO) => row.id"
      :bordered="false"
      size="small"
      remote
      :pagination="pagination"
      @update:page="(p: number) => handlePageChange(p, pageSize)"
      @update:page-size="(s: number) => handlePageChange(1, s)"
    />

    <!-- 新增组织 -->
    <n-modal
      v-model:show="formVisible"
      :title="editingId != null ? '编辑组织' : '新增组织'"
      preset="dialog"
      positive-text="确定"
      negative-text="取消"
      :positive-button-props="{ loading: submitting, type: 'primary' }"
      :style="{ width: '480px' }"
      :mask-closable="false"
      @positive-click="handleSubmit"
      @negative-click="() => (formVisible = false)"
    >
      <n-form ref="formRef" :model="formState" label-placement="top">
        <n-form-item
          label="组织名称"
          path="name"
          :rule="{ required: true, message: '请输入组织名称' }"
        >
          <n-input v-model:value="formState.name" />
        </n-form-item>
        <n-form-item
          label="组织编码"
          path="code"
          :rule="[
            { required: true, message: '请输入组织编码' },
            {
              pattern: /^[A-Za-z0-9_-]+$/,
              message: '仅支持字母、数字、下划线、连字符',
            },
          ]"
        >
          <n-input v-model:value="formState.code" placeholder="如 org-rd" />
        </n-form-item>
        <n-form-item label="描述" path="description">
          <n-input type="textarea" v-model:value="formState.description" :rows="3" />
        </n-form-item>
        <n-form-item label="状态" path="status">
          <n-select v-model:value="formState.status" :options="statusOptions" />
        </n-form-item>
      </n-form>
    </n-modal>
  </div>
</template>
