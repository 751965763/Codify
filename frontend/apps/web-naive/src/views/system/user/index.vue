<script setup lang="ts">
defineOptions({ name: 'SystemUser' });
import { computed, h, reactive, ref, resolveDirective, withDirectives } from 'vue';
import type { DataTableColumns, FormInst } from 'naive-ui';
import { NButton, NIcon, NTooltip, NSpace, NTag, useDialog, useMessage } from 'naive-ui';
import { assignUserRoles,
  createUser,
  deleteUser,
  importUsers,
  pageUsers,
  updateUser,  resetUserPassword } from '#/api/system/user';
import { listOrganizations } from '#/api/system/organization';
import type { OrganizationDTO } from '#/api/system/organization';
import { listRoles } from '#/api/system/role';
import type { RoleDTO } from '#/api/system/role';
import type { UserCreateRequest, UserDTO, UserImportResult, UserImportRow, UserUpdateRequest } from '#/api/system/user';
import { courseApi } from '#/api/codify/course';
import { EditIcon, DeleteIcon, SafetyIcon, BookIcon } from '../../codify/icons';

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
const roles = ref<RoleDTO[]>([]);
/** 学生角色 id 集合（用于判断列表行是否为可加入课程的学生） */
const studentRoleIds = computed(() =>
  roles.value.filter((r) => r.code === 'student').map((r) => r.id),
);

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
    roles.value = list ?? [];
    roleOptions.value = roles.value.map((r: RoleDTO) => ({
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

// ===================== 重置密码（管理员） =====================
async function handleResetPassword(row: UserDTO) {
  dialog.warning({
    title: '重置密码',
    content: `确定重置「${row.username}」的密码？将自动生成 8 位临时密码，且该用户已登录的其他会话将失效。`,
    positiveText: '重置',
    negativeText: '取消',
    async onPositiveClick() {
      const resp = await resetUserPassword(row.id);
      dialog.success({
        title: '重置成功',
        content: `「${row.username}」的临时密码为：${resp.tempPassword}，请转告学生并提醒首次登录后修改。`,
        positiveText: '已记下',
      });
    },
  });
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

// ===================== 加入课程（仅学生角色可用） =====================
const enrollVisible = ref(false);
const enrollSubmitting = ref(false);
const enrollTarget = ref<null | UserDTO>(null);
const enrollCourseId = ref<null | number>(null);
const enrollClassId = ref<null | number>(null);
const courseOptions = ref<{ label: string; value: number }[]>([]);
const courseClassOptions = ref<{ label: string; value: number }[]>([]);

function isStudentUser(row: UserDTO) {
  return (row.roleIds ?? []).some((id) => studentRoleIds.value.includes(id));
}

async function openEnrollCourse(row: UserDTO) {
  enrollTarget.value = row;
  enrollCourseId.value = null;
  enrollClassId.value = null;
  courseClassOptions.value = [];
  enrollVisible.value = true;
  if (courseOptions.value.length === 0) {
    try {
      const list = await courseApi.listVisibleCourses();
      courseOptions.value = (list ?? []).map((c) => ({
        label: `${c.name}（${c.code}）`,
        value: c.id,
      }));
    } catch {
      // 错误提示由 request 拦截器统一处理
    }
  }
}

async function handleEnrollCourseChange(courseId: null | number) {
  enrollClassId.value = null;
  courseClassOptions.value = [];
  if (courseId == null) {
    return;
  }
  try {
    const list = await courseApi.listClasses(courseId);
    courseClassOptions.value = (list ?? []).map((c) => ({
      label: c.name,
      value: c.id,
    }));
  } catch {
    // 错误提示由 request 拦截器统一处理
  }
}

async function handleEnrollSubmit() {
  if (!enrollTarget.value) {
    return false;
  }
  if (enrollCourseId.value == null) {
    message.warning('请选择课程');
    return false;
  }
  enrollSubmitting.value = true;
  try {
    const res = await courseApi.importEnrollments(enrollCourseId.value, {
      classId: enrollClassId.value,
      usernames: [enrollTarget.value.username],
    });
    if (res.imported > 0) {
      message.success(`已将「${enrollTarget.value.username}」加入课程`);
    } else if ((res.skipped ?? []).length > 0) {
      message.warning('该学生已在所选课程中，无需重复添加');
    } else if ((res.notFound ?? []).length > 0) {
      message.error('未找到该用户，添加失败');
    } else {
      message.warning('未添加任何记录');
    }
    enrollVisible.value = false;
  } catch {
    return false;
  } finally {
    enrollSubmitting.value = false;
  }
  return false;
}

// ===================== 批量导入 =====================
const importVisible = ref(false);
const importSubmitting = ref(false);
const importText = ref('');
const importResult = ref<null | UserImportResult>(null);

function openImport() {
  importText.value = '';
  importResult.value = null;
  importVisible.value = true;
}

/** 解析粘贴/CSV 文本：用户名[,\t;]昵称[,\t;]所属组织，自动跳过表头与空行。 */
function parseImportRows(text: string): UserImportRow[] {
  const rows: UserImportRow[] = [];
  for (const raw of text.split(/\r?\n/)) {
    const line = raw.trim();
    if (!line) continue;
    const [username = '', nickname = '', orgName = ''] = line
      .split(/[,;\t]/)
      .map((s) => s.trim());
    if (!username || /^(用户名|username)$/i.test(username)) continue;
    rows.push({ username, nickname: nickname || undefined, orgName: orgName || undefined });
  }
  return rows;
}

function handleImportFileChange(event: Event) {
  const input = event.target as HTMLInputElement;
  const file = input.files?.[0];
  if (!file) return;
  const reader = new FileReader();
  reader.onload = () => {
    importText.value = String(reader.result ?? '').replace(/^\uFEFF/, '');
    importResult.value = null;
  };
  reader.readAsText(file, 'utf-8');
  input.value = '';
}

async function handleImport() {
  const rows = parseImportRows(importText.value);
  if (rows.length === 0) {
    message.warning('请粘贴至少一行数据（用户名,昵称,所属组织）');
    return false;
  }
  importSubmitting.value = true;
  try {
    const res = await importUsers(rows);
    importResult.value = res;
    if (res.imported > 0) {
      message.success(`成功导入 ${res.imported} 个用户，初始密码 ${res.defaultPassword}`);
      loadUsers();
    } else {
      message.warning('没有导入任何用户，请查看失败原因');
    }
  } catch {
    return false;
  } finally {
    importSubmitting.value = false;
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
    width: 230,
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
                    type: 'warning',
                    size: 'small',
                    onClick: () => handleResetPassword(row),
                  },
                  () => h(NIcon, null, () => h(DeleteIcon)),
                ),
                [[accessDirective!, 'user:update']],
              ),
            default: () => '重置密码',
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
        isStudentUser(row)
          ? h(
              NTooltip,
              { trigger: 'hover' },
              {
                trigger: () =>
                  withDirectives(
                    h(
                      NButton,
                      {
                        text: true,
                        type: 'info',
                        size: 'small',
                        onClick: () => openEnrollCourse(row),
                      },
                      () => h(NIcon, null, () => h(BookIcon)),
                    ),
                    [[accessDirective!, 'edu:enroll:import']],
                  ),
                default: () => '加入课程',
              },
            )
          : null,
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
      <n-button v-access="'user:add'" @click="openImport">批量导入</n-button>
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

    <!-- 批量导入用户：用户名 / 昵称 / 所属组织 -->
    <n-modal
      v-model:show="importVisible"
      title="批量导入用户"
      preset="dialog"
      positive-text="开始导入"
      negative-text="关闭"
      :positive-button-props="{ loading: importSubmitting, type: 'primary' }"
      :style="{ width: '680px' }"
      :mask-closable="false"
      @positive-click="handleImport"
      @negative-click="() => (importVisible = false)"
    >
      <div class="space-y-1 text-xs text-gray-500 dark:text-gray-400">
        <div>
          每行一个用户，格式：
          <code class="rounded bg-gray-100 px-1 dark:bg-gray-800">用户名,昵称,所属组织</code>
          （逗号 / 分号 / 制表符分隔，可直接从 Excel 粘贴，首行表头会自动跳过）。
        </div>
        <div>所属组织需在「组织管理」中已存在；昵称、组织可留空，昵称留空时使用用户名。</div>
        <div>成功导入的用户初始密码统一为 <b>Codify@123</b>，用户名重复或组织不存在时仅跳过该行。</div>
      </div>

      <n-input
        v-model:value="importText"
        class="mt-3"
        type="textarea"
        :rows="9"
        placeholder="student10,张三,计算机学院&#10;student11,李四,软件工程系&#10;student12,王五,"
        @update:value="importResult = null"
      />

      <div class="mt-2 flex items-center justify-between">
        <label class="cursor-pointer text-sm text-blue-500 hover:underline">
          选择 CSV / TXT 文件
          <input
            class="hidden"
            type="file"
            accept=".csv,.txt,text/csv,text/plain"
            @change="handleImportFileChange"
          />
        </label>
        <span class="text-xs text-gray-400">
          共 {{ parseImportRows(importText).length }} 行有效数据
        </span>
      </div>

      <div
        v-if="importResult"
        class="mt-3 rounded-lg bg-gray-50 p-3 text-xs dark:bg-gray-800"
      >
        <div class="font-medium">
          导入完成：成功 {{ importResult.imported }} 条，跳过 {{ importResult.skipped }} 条
        </div>
        <div
          v-if="importResult.errors.length > 0"
          class="mt-1 max-h-32 overflow-auto text-red-500"
        >
          <div v-for="(err, idx) in importResult.errors" :key="idx">{{ err }}</div>
        </div>
      </div>
    </n-modal>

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

    <!-- 加入课程（仅学生） -->
    <n-modal
      v-model:show="enrollVisible"
      :title="enrollTarget ? `加入课程 - ${enrollTarget.username}` : '加入课程'"
      preset="dialog"
      positive-text="确定"
      negative-text="取消"
      :positive-button-props="{ loading: enrollSubmitting, type: 'primary' }"
      :style="{ width: '520px' }"
      :mask-closable="false"
      @positive-click="handleEnrollSubmit"
      @negative-click="() => (enrollVisible = false)"
    >
      <n-form label-placement="top">
        <n-form-item label="课程" required>
          <n-select
            v-model:value="enrollCourseId"
            :options="courseOptions"
            filterable
            placeholder="请选择课程"
            style="width: 100%"
            @update:value="handleEnrollCourseChange"
          />
        </n-form-item>
        <n-form-item label="班级">
          <n-select
            v-model:value="enrollClassId"
            :options="courseClassOptions"
            clearable
            placeholder="可选，不选则仅加入课程"
            style="width: 100%"
            :disabled="enrollCourseId == null"
          />
        </n-form-item>
      </n-form>
    </n-modal>
  </div>
</template>
