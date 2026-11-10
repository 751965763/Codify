<script setup lang="ts">
defineOptions({ name: 'SystemUser' });
import { computed, h, reactive, ref, resolveDirective, withDirectives } from 'vue';
import type { DataTableColumns, FormInst } from 'naive-ui';
import { NButton, NIcon, NTooltip, NSpace, NTag, useDialog, useMessage } from 'naive-ui';
import {
  assignUserRoles,
  createUser,
  deleteUser,
  pageUsers,
  updateUser,
} from '#/api/system/user';
import { listOrganizations } from '#/api/system/organization';
import type { OrganizationDTO } from '#/api/system/organization';
import { listRoles } from '#/api/system/role';
import type { RoleDTO } from '#/api/system/role';
import type { UserCreateRequest, UserDTO, UserUpdateRequest } from '#/api/system/user';
import { EditIcon, DeleteIcon, SafetyIcon } from '../../shellforge/icons';

const message = useMessage();
const dialog = useDialog();
const accessDirective = resolveDirective('access');

const loading = ref(false);
const keyword = ref('');
const filterOrgId = ref<number | null>(null);
const data = ref<UserDTO[]>([]);
const total = ref(0);
const current = ref(1);
const pageSize = ref(20);

const orgOptions = ref<{ label: string; value: number }[]>([]);
const roleOptions = ref<{ label: string; value: number }[]>([]);

const statusOptions = [
  { label: '启用', value: 1 },
  { label: '禁用', value: 0 },
];

async function loadOrganizations() {
  try {
    const list = await listOrganizations();
    orgOptions.value = (list ?? []).map((o: OrganizationDTO) => ({
      label: o.name,
      value: o.id,
    }));
  } catch {
    // 忽略，权限不足时下拉为空
  }
}

async function loadRoles() {
  try {
    const list = await listRoles();
    roleOptions.value = (list ?? []).map((r: RoleDTO) => ({
      label: r.name,
      value: r.id,
    }));
  } catch {
    // 忽略，权限不足时下拉为空
  }
}

async function loadUsers() {
  loading.value = true;
  try {
    const res = await pageUsers({
      keyword: keyword.value || undefined,
      orgId: filterOrgId.value ?? undefined,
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
  loadUsers();
}

function handleSearch() {
  current.value = 1;
  loadUsers();
}

const pagination = computed(() => ({
  page: current.value,
  pageSize: pageSize.value,
  itemCount: total.value,
  showSizePicker: true,
  pageSizes: [10, 20, 30, 40, 50],
  prefix: ({ itemCount }: { itemCount: number }) => `共 ${itemCount} 条`,
}));

// ---- 新增（仅创建，不复用编辑） ----
const formVisible = ref(false);
const submitting = ref(false);
const formRef = ref<FormInst | null>(null);
const editingId = ref<number | null>(null);
const formState = reactive<
  UserCreateRequest & { confirmPassword?: string; orgId?: number }
>({
  username: '',
  nickname: '',
  password: '',
  confirmPassword: '',
  status: 1,
  email: '',
  phone: '',
  orgId: undefined,
});

function resetForm() {
  Object.assign(formState, {
    username: '',
    nickname: '',
    password: '',
    confirmPassword: '',
    status: 1,
    email: '',
    phone: '',
    orgId: undefined,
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
  if (editingId.value == null && formState.password !== formState.confirmPassword) {
    message.error('两次输入的密码不一致');
    return false;
  }
  submitting.value = true;
  try {
    if (editingId.value != null) {
      const payload: UserUpdateRequest = {
        username: formState.username,
        nickname: formState.nickname || undefined,
        status: formState.status,
        email: formState.email || undefined,
        phone: formState.phone || undefined,
        orgId: formState.orgId ?? undefined,
      };
      await updateUser(editingId.value, payload);
      message.success('已更新');
    } else {
      const payload: UserCreateRequest = {
        username: formState.username,
        nickname: formState.nickname || undefined,
        password: formState.password,
        status: formState.status,
        email: formState.email || undefined,
        phone: formState.phone || undefined,
        orgId: formState.orgId ?? undefined,
      };
      await createUser(payload);
      message.success('已创建');
    }
    formVisible.value = false;
    loadUsers();
  } catch {
    return false;
  } finally {
    submitting.value = false;
  }
  return false;
}

// ===================== 编辑 / 删除 =====================
function openEdit(row: UserDTO) {
  editingId.value = row.id;
  Object.assign(formState, {
    username: row.username,
    nickname: row.nickname ?? '',
    password: '',
    confirmPassword: '',
    status: row.status ?? 1,
    email: row.email ?? '',
    phone: row.phone ?? '',
    orgId: row.orgId,
  });
  formVisible.value = true;
}

function handleDelete(row: UserDTO) {
  dialog.warning({
    title: '确认删除',
    content: `确定删除「${row.username}」吗？`,
    positiveText: '删除',
    negativeText: '取消',
    async onPositiveClick() {
      await deleteUser(row.id);
      message.success('已删除');
      loadUsers();
    },
  });
}

// ===================== 关联角色 =====================
const assignVisible = ref(false);
const assignSubmitting = ref(false);
const assignTarget = ref<null | UserDTO>(null);
const selectedRoleIds = ref<number[]>([]);

function openAssignRoles(row: UserDTO) {
  assignTarget.value = row;
  selectedRoleIds.value = [...(row.roleIds ?? [])];
  assignVisible.value = true;
}

async function handleAssignRoles() {
  if (!assignTarget.value) {
    return false;
  }
  assignSubmitting.value = true;
  try {
    await assignUserRoles(assignTarget.value.id, selectedRoleIds.value);
    message.success('已保存');
    assignVisible.value = false;
    loadUsers();
  } catch {
    // 错误提示由 request 拦截器统一处理
    return false;
  } finally {
    assignSubmitting.value = false;
  }
  return false;
}

const columns: DataTableColumns<UserDTO> = [
  { title: '用户名', key: 'username', width: 120, ellipsis: true },
  { title: '昵称', key: 'nickname', width: 110, ellipsis: true },
  {
    title: '所属组织',
    key: 'orgName',
    width: 140,
    ellipsis: true,
    render: (row: UserDTO) => row.orgName || '—',
  },
  {
    title: '状态',
    key: 'status',
    width: 90,
    align: 'center',
    render: (row: UserDTO) =>
      h(
        NTag,
        { type: row.status === 1 ? 'success' : 'error' },
        () => (row.status === 1 ? '启用' : '禁用'),
      ),
  },
  { title: '邮箱', key: 'email', width: 160, ellipsis: true },
  { title: '手机号', key: 'phone', width: 130 },
  {
    title: '操作',
    key: 'actions',
    width: 190,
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
                [[accessDirective!, 'user:update']],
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
                  {
                    text: true,
                    type: 'primary',
                    size: 'small',
                    onClick: () => openAssignRoles(row),
                  },
                  () => h(NIcon, null, () => h(SafetyIcon)),
                ),
                [[accessDirective!, 'user:assign']],
              ),
            default: () => '关联角色',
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
                [[accessDirective!, 'user:delete']],
              ),
            default: () => '删除',
          },
        ),
      ]),
  },
];

// 初始化：setup 顶层直接加载（对齐章节页约定，避免 KeepAlive 下 onMounted 时机问题）
loadOrganizations();
loadRoles();
loadUsers();
</script>

<template>
  <div class="p-4">
    <!-- 搜索行 -->
    <div class="mb-4 flex flex-wrap items-center gap-3">
      <n-input
        v-model:value="keyword"
        placeholder="按用户名 / 昵称搜索"
        clearable
        style="width: 240px"
        @keydown.enter="handleSearch"
      />
      <n-select
        v-model:value="filterOrgId"
        :options="orgOptions"
        placeholder="所属组织"
        clearable
        filterable
        style="width: 200px"
        @update:value="handleSearch"
      />
      <n-button v-access="'user:list'"  @click="handleSearch">搜索</n-button>
      <n-button v-access="'user:add'" type="primary" @click="openCreate">新增用户</n-button>
    </div>

    <!-- 查询结果列表（仅展示列，无操作列） -->
    <n-data-table
      :columns="columns"
      :data="data"
      :loading="loading"
      :row-key="(row: UserDTO) => row.id"
      :bordered="false"
      size="small"
      remote
      :pagination="pagination"
      @update:page="(p: number) => handlePageChange(p, pageSize)"
      @update:page-size="(s: number) => handlePageChange(1, s)"
    />

    <!-- 新增用户 -->
    <n-modal
      v-model:show="formVisible"
      :title="editingId != null ? '编辑用户' : '新增用户'"
      preset="dialog"
      positive-text="确定"
      negative-text="取消"
      :positive-button-props="{ loading: submitting, type: 'primary' }"
      :style="{ width: '520px' }"
      :mask-closable="false"
      @positive-click="handleSubmit"
      @negative-click="() => (formVisible = false)"
    >
      <n-form ref="formRef" :model="formState" label-placement="top">
        <n-form-item
          label="用户名"
          path="username"
          :rule="{ required: true, message: '请输入用户名' }"
        >
          <n-input v-model:value="formState.username" />
        </n-form-item>
        <n-form-item label="昵称" path="nickname">
          <n-input v-model:value="formState.nickname" placeholder="可选" />
        </n-form-item>
        <n-form-item
          v-if="!editingId"
          label="密码"
          path="password"
          :rule="{ required: true, min: 6, message: '请输入至少 6 位密码' }"
        >
          <n-input type="password" v-model:value="formState.password" />
        </n-form-item>
        <n-form-item
          v-if="!editingId"
          label="确认密码"
          path="confirmPassword"
          :rule="[
            { required: true, message: '请再次输入密码' },
            {
              validator: (_rule: unknown, value: string) => value === formState.password,
              message: '两次输入的密码不一致',
              trigger: ['input', 'blur'],
            },
          ]"
        >
          <n-input type="password" v-model:value="formState.confirmPassword" />
        </n-form-item>
        <n-form-item label="所属组织" path="orgId">
          <n-select
            v-model:value="formState.orgId"
            :options="orgOptions"
            clearable
            placeholder="可选，分配用户到组织"
            style="width: 100%"
          />
        </n-form-item>
        <n-form-item label="状态" path="status">
          <n-select v-model:value="formState.status" :options="statusOptions" />
        </n-form-item>
        <n-form-item label="邮箱" path="email">
          <n-input v-model:value="formState.email" placeholder="可选" />
        </n-form-item>
        <n-form-item label="手机号" path="phone">
          <n-input v-model:value="formState.phone" placeholder="可选" />
        </n-form-item>
      </n-form>
    </n-modal>

    <!-- 关联角色 -->
    <n-modal
      v-model:show="assignVisible"
      :title="assignTarget ? `关联角色 - ${assignTarget.username}` : '关联角色'"
      preset="dialog"
      positive-text="确定"
      negative-text="取消"
      :positive-button-props="{ loading: assignSubmitting, type: 'primary' }"
      :style="{ width: '520px' }"
      :mask-closable="false"
      @positive-click="handleAssignRoles"
      @negative-click="() => (assignVisible = false)"
    >
      <n-select
        v-model:value="selectedRoleIds"
        :options="roleOptions"
        multiple
        filterable
        clearable
        placeholder="请选择角色"
        style="width: 100%"
      />
    </n-modal>
  </div>
</template>
