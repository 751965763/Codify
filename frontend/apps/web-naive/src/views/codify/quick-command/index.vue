<script setup lang="ts">
defineOptions({ name: 'HostsQuickcommand' });
import { computed, h, onDeactivated, reactive, ref, watch, resolveDirective, withDirectives } from 'vue';
import type { FormInst } from 'naive-ui';
import { NButton, NIcon, NSpace, NTag, NTooltip, useDialog, useMessage } from 'naive-ui';
import { AddIcon, AppstoreIcon, DeleteIcon, EditIcon, SearchIcon, GridIcon, ListIcon } from '../icons';
const message = useMessage();
const dialog = useDialog();
const accessDirective = resolveDirective('access');
import { exportTable } from '#/utils/export';

import dayjs from 'dayjs';
import {
  quickCommandApi,
  quickCommandGroupApi,
  type QuickCommandDTO,
  type QuickCommandGroupDTO,
  type QuickCommandGroupCreateRequest,
  type QuickCommandGroupUpdateRequest,
  type QuickCommandCreateRequest,
  type QuickCommandUpdateRequest,
} from '#/api/codify/quick-command';

// ===================== 视图切换 =====================
const viewMode = ref<'list' | 'card'>(
  (localStorage.getItem('codify-quick-command-view-mode') as 'list' | 'card') || 'card',
);

function setViewMode(mode: 'list' | 'card') {
  viewMode.value = mode;
  localStorage.setItem('codify-quick-command-view-mode', mode);
}

// ===================== 分组（顶部下拉） =====================
const groupLoading = ref(false);
const groups = ref<QuickCommandGroupDTO[]>([]);
const selectedGroupId = ref<number | null>(null);

const groupSelectOptions = computed(() =>
  groups.value.map((g) => ({ label: g.name, value: g.id })),
);

const selectedGroup = computed(() =>
  groups.value.find((g) => g.id === selectedGroupId.value),
);

async function loadGroups() {
  groupLoading.value = true;
  try {
    groups.value = (await quickCommandGroupApi.listQuickCommandGroups()) ?? [];
    if (
      selectedGroupId.value == null &&
      groups.value.length &&
      groups.value[0]?.id != null
    ) {
      selectedGroupId.value = groups.value[0]!.id;
    }
  } catch {
    // 拦截器统一处理
  } finally {
    groupLoading.value = false;
  }
}

// ===================== 命令分组管理 Drawer =====================
const groupDrawerVisible = ref(false);

function openGroupDrawer() {
  groupDrawerVisible.value = true;
}

// 分组增删改（在 Drawer 内）
const groupFormVisible = ref(false);
const groupEditingId = ref<number | null>(null);
const groupSubmitting = ref(false);
const groupFormRef = ref<FormInst | null>(null);
const groupFormState = reactive<QuickCommandGroupCreateRequest & { id?: number }>({
  id: undefined,
  name: '',
  description: '',
  sort: 0,
  status: 1,
});

function resetGroupForm() {
  Object.assign(groupFormState, {
    id: undefined,
    name: '',
    description: '',
    sort: 0,
    status: 1,
  });
  groupFormRef.value?.restoreValidation();
}

function openCreateGroup() {
  groupEditingId.value = null;
  resetGroupForm();
  groupFormVisible.value = true;
}

function openEditGroup(record: QuickCommandGroupDTO) {
  groupEditingId.value = record.id;
  Object.assign(groupFormState, {
    id: record.id,
    name: record.name,
    description: record.description ?? '',
    sort: record.sort ?? 0,
    status: record.status ?? 1,
  });
  groupFormVisible.value = true;
}

async function handleSubmitGroup() {
  try {
    await groupFormRef.value?.validate();
  } catch {
    return false;
  }
  groupSubmitting.value = true;
  try {
    if (groupEditingId.value != null) {
      const payload: QuickCommandGroupUpdateRequest = {
        name: groupFormState.name,
        description: groupFormState.description || undefined,
        sort: groupFormState.sort,
        status: groupFormState.status,
      };
      await quickCommandGroupApi.updateQuickCommandGroup(
        groupEditingId.value,
        payload,
      );
      message.success('已更新');
    } else {
      const payload: QuickCommandGroupCreateRequest = {
        name: groupFormState.name,
        description: groupFormState.description || undefined,
        sort: groupFormState.sort,
        status: groupFormState.status,
      };
      await quickCommandGroupApi.createQuickCommandGroup(payload);
      message.success('已创建');
    }
    groupFormVisible.value = false;
    await loadGroups();
  } catch {
    return false;
  } finally {
    groupSubmitting.value = false;
  }
  return false;
}

function handleDeleteGroup(record: QuickCommandGroupDTO) {
  dialog.warning({
    title: '确认删除分组',
    content: `确定要删除分组「${record.name}」吗？若分组下仍有命令，请先清空后再删除。`,
    positiveText: '删除',
    negativeText: '取消',
    async onPositiveClick() {
      await quickCommandGroupApi.deleteQuickCommandGroup(record.id);
      message.success('已删除');
      if (selectedGroupId.value === record.id) {
        selectedGroupId.value = null;
      }
      await loadGroups();
    },
  });
}

// ===================== 命令 =====================
const cmdLoading = ref(false);
const keyword = ref('');
const commands = ref<QuickCommandDTO[]>([]);
const cmdTotal = ref(0);
const cmdCurrent = ref(1);
const cmdPageSize = ref(20);

async function loadCommands() {
  if (selectedGroupId.value == null) {
    commands.value = [];
    cmdTotal.value = 0;
    return;
  }
  cmdLoading.value = true;
  try {
    const res = await quickCommandApi.pageQuickCommands({
      groupId: selectedGroupId.value,
      keyword: keyword.value || undefined,
      current: cmdCurrent.value,
      size: cmdPageSize.value,
    });
    commands.value = res?.records ?? [];
    cmdTotal.value = res?.total ?? 0;
  } catch {
    // 拦截器统一处理
  } finally {
    cmdLoading.value = false;
  }
}

function handleCmdPageChange(page: number, size: number) {
  cmdCurrent.value = page;
  cmdPageSize.value = size;
  loadCommands();
}

function handleCmdSearch() {
  cmdCurrent.value = 1;
  loadCommands();
}

function selectGroup(id: number) {
  selectedGroupId.value = id;
  cmdCurrent.value = 1;
  loadCommands();
}

watch(selectedGroupId, (val) => {
  if (val != null) {
    cmdCurrent.value = 1;
    loadCommands();
  }
});

// 命令增删改
const cmdFormVisible = ref(false);
const cmdEditingId = ref<number | null>(null);
const cmdSubmitting = ref(false);
const cmdFormRef = ref<FormInst | null>(null);
const cmdFormState = reactive<QuickCommandCreateRequest & { id?: number }>({
  id: undefined,
  groupId: 0,
  name: '',
  content: '',
  sort: 0,
  status: 1,
});

function resetCmdForm() {
  Object.assign(cmdFormState, {
    id: undefined,
    groupId: selectedGroupId.value ?? 0,
    name: '',
    content: '',
    sort: 0,
    status: 1,
  });
  cmdFormRef.value?.restoreValidation();
}

function openCreateCmd() {
  if (selectedGroupId.value == null) {
    message.warning('请先选择分组');
    return;
  }
  cmdEditingId.value = null;
  resetCmdForm();
  cmdFormVisible.value = true;
}

function openEditCmd(record: QuickCommandDTO) {
  cmdEditingId.value = record.id;
  Object.assign(cmdFormState, {
    id: record.id,
    groupId: record.groupId,
    name: record.name,
    content: record.content ?? '',
    sort: record.sort ?? 0,
    status: record.status ?? 1,
  });
  cmdFormVisible.value = true;
}

async function handleSubmitCmd() {
  try {
    await cmdFormRef.value?.validate();
  } catch {
    return false;
  }
  if (!cmdFormState.groupId) {
    message.warning('请选择所属分组');
    return false;
  }
  cmdSubmitting.value = true;
  try {
    if (cmdEditingId.value != null) {
      const payload: QuickCommandUpdateRequest = {
        groupId: cmdFormState.groupId,
        name: cmdFormState.name,
        content: cmdFormState.content,
        sort: cmdFormState.sort,
        status: cmdFormState.status,
      };
      await quickCommandApi.updateQuickCommand(cmdEditingId.value, payload);
      message.success('已更新');
    } else {
      const payload: QuickCommandCreateRequest = {
        groupId: cmdFormState.groupId,
        name: cmdFormState.name,
        content: cmdFormState.content,
        sort: cmdFormState.sort,
        status: cmdFormState.status,
      };
      await quickCommandApi.createQuickCommand(payload);
      message.success('已创建');
    }
    cmdFormVisible.value = false;
    loadCommands();
  } catch {
    return false;
  } finally {
    cmdSubmitting.value = false;
  }
  return false;
}

function handleDeleteCmd(record: QuickCommandDTO) {
  dialog.warning({
    title: '确认删除',
    content: `确定要删除命令「${record.name}」吗？`,
    positiveText: '删除',
    negativeText: '取消',
    async onPositiveClick() {
      await quickCommandApi.deleteQuickCommand(record.id);
      message.success('已删除');
      loadCommands();
    },
  });
}

async function handleExport() {
  if (selectedGroupId.value == null) {
    message.warning('请先选择分组');
    return;
  }
  try {
    const res = await quickCommandApi.pageQuickCommands({
      groupId: selectedGroupId.value,
      current: 1,
      size: 10000,
    });
    const rows = res?.records ?? [];
    exportTable<QuickCommandDTO>({
      filename: `快速命令_${selectedGroup.value?.name ?? ''}_${dayjs().format(
        'YYYYMMDD',
      )}`,
      columns: [
        { title: '名称', dataIndex: 'name' },
        { title: '命令内容', dataIndex: 'content' },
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

const groupTreeOptions = computed(() =>
  groups.value.map((g) => ({ value: g.id, label: g.name, key: g.id })),
);

const cmdPagination = computed(() => ({
  page: cmdCurrent.value,
  pageSize: cmdPageSize.value,
  itemCount: cmdTotal.value,
  showSizePicker: true,
  pageSizes: [10, 20, 50],
  prefix: ({ itemCount }: { itemCount: number }) => `共 ${itemCount} 条`,
}));

const cmdColumns = [
  { title: '名称', dataIndex: 'name', key: 'name', width: 140, ellipsis: true },
  {
    title: '命令内容',
    dataIndex: 'content',
    key: 'content',
    ellipsis: true,
    render: (row: QuickCommandDTO) => h('span', { class: 'line-clamp-2' }, row.content),
  },
  { title: '排序', dataIndex: 'sort', key: 'sort', width: 80, align: 'center' as const },
  {
    title: '状态',
    dataIndex: 'status',
    key: 'status',
    width: 90,
    align: 'center' as const,
    render: (row: QuickCommandDTO) =>
      h(
        NTag,
        { type: row.status === 1 ? 'success' : 'error', size: 'small' },
        () => (row.status === 1 ? '启用' : '禁用'),
      ),
  },
  {
    title: '操作',
    key: 'action',
    width: 140,
    fixed: 'right' as const,
    render: (row: QuickCommandDTO) =>
      h(NSpace, null, () => [
        h(
          NTooltip,
          { trigger: 'hover' },
          {
            trigger: () =>
              withDirectives(
                h(
                  NButton,
                  { text: true, type: 'primary', size: 'small', onClick: () => openEditCmd(row) },
                  () => h(NIcon, null, () => h(EditIcon)),
                ),
                [[accessDirective, 'command:update']],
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
                    size: 'small',
                    type: 'error',
                    onClick: () => handleDeleteCmd(row),
                  },
                  () => h(NIcon, null, () => h(DeleteIcon)),
                ),
                [[accessDirective, 'command:delete']],
              ),
            default: () => '删除',
          },
        ),
      ]),
  },
];

loadGroups();

// 离开页面时关闭所有弹窗，避免 KeepAlive 缓存残留状态
onDeactivated(() => {
  cmdFormVisible.value = false;
  groupFormVisible.value = false;
});
</script>

<template>
  <div class="flex h-full flex-col p-4">
    <!-- 顶部工具栏：分组下拉 + 搜索 + 视图切换 -->
    <div class="mb-4 flex flex-wrap items-center gap-3">
      <n-select
        v-model:value="selectedGroupId"
        :options="groupSelectOptions"
        placeholder="选择命令分组"
        style="width: 200px"
        @update:value="selectGroup"
      />
      <n-input
        v-model:value="keyword"
        placeholder="按名称搜索"
        clearable
        style="width: 220px"
        @keydown.enter="handleCmdSearch"
      >
        <template #prefix><n-icon><SearchIcon /></n-icon></template>
      </n-input>
      <n-button @click="handleCmdSearch">搜索</n-button>
      <n-button v-access="'command:add'" type="primary" @click="openCreateCmd">
        新增命令
      </n-button>
      <n-button v-access="'command:export'" @click="handleExport">导出</n-button>
      <n-button @click="openGroupDrawer">
        <template #icon><n-icon><AppstoreIcon /></n-icon></template>
        命令分组管理
      </n-button>

      <span v-if="selectedGroup" class="text-gray-500">
        当前分组：{{ selectedGroup.name }}
      </span>

      <div class="ml-auto">
        <n-button-group>
          <n-button
            :type="viewMode === 'card' ? 'primary' : 'default'"
            size="small"
            @click="setViewMode('card')"
          >
            <template #icon><n-icon><GridIcon /></n-icon></template>
            卡片
          </n-button>
          <n-button
            :type="viewMode === 'list' ? 'primary' : 'default'"
            size="small"
            @click="setViewMode('list')"
          >
            <template #icon><n-icon><ListIcon /></n-icon></template>
            列表
          </n-button>
        </n-button-group>
      </div>
    </div>

    <!-- 列表视图 -->
    <n-data-table
      v-if="viewMode === 'list'"
      :columns="cmdColumns"
      :data="commands"
      :loading="cmdLoading"
      :row-key="(row: QuickCommandDTO) => row.id"
      :scroll-x="900"
      class="flex-1"
      :pagination="cmdPagination"
      @update:page="(p: number) => handleCmdPageChange(p, cmdPageSize)"
      @update:page-size="(s: number) => handleCmdPageChange(1, s)"
    />

    <!-- 卡片视图 -->
    <n-spin v-else :show="cmdLoading" class="flex-1 overflow-auto">
      <div v-if="commands.length" class="grid grid-cols-1 sm:grid-cols-2 md:grid-cols-3 lg:grid-cols-4 gap-4">
        <n-card
          v-for="cmd in commands"
          :key="cmd.id"
          hoverable
          size="small"
        >
          <template #header>
            <span class="truncate" :title="cmd.name">{{ cmd.name }}</span>
          </template>
          <template #header-extra>
            <n-tag :type="cmd.status === 1 ? 'success' : 'error'" size="small">
              {{ cmd.status === 1 ? '启用' : '禁用' }}
            </n-tag>
          </template>

          <div class="mb-3">
            <pre class="max-h-24 overflow-auto whitespace-pre-wrap break-all rounded bg-gray-50 p-2 text-xs">{{ cmd.content }}</pre>
          </div>

          <n-descriptions :column="1" size="small" class="mb-3">
            <n-descriptions-item label="分组">
              {{ selectedGroup?.name || '—' }}
            </n-descriptions-item>
            <n-descriptions-item label="排序">
              {{ cmd.sort }}
            </n-descriptions-item>
          </n-descriptions>

          <div class="flex justify-end gap-1">
            <n-tooltip trigger="hover">
              <template #trigger>
                <n-button
                  v-access="'command:update'"
                  text
                  size="small"
                  type="primary"
                  @click="openEditCmd(cmd)"
                >
                  <template #icon><n-icon><EditIcon /></n-icon></template>
                </n-button>
              </template>
              编辑
            </n-tooltip>
            <n-tooltip trigger="hover">
              <template #trigger>
                <n-button
                  v-access="'command:delete'"
                  text
                  size="small"
                  type="error"
                  @click="handleDeleteCmd(cmd)"
                >
                  <template #icon><n-icon><DeleteIcon /></n-icon></template>
                </n-button>
              </template>
              删除
            </n-tooltip>
          </div>
        </n-card>
      </div>
      <n-empty v-else description="暂无命令" class="mt-16" />
    </n-spin>

    <!-- 命令分组管理 Drawer -->
    <n-drawer v-model:show="groupDrawerVisible" width="420px">
      <n-drawer-content title="命令分组管理" closable>
        <div class="mb-3 flex items-center gap-2">
          <n-button v-access="'command:group:add'" size="small" @click="openCreateGroup">
            <template #icon><n-icon><AddIcon /></n-icon></template>
            新增分组
          </n-button>
        </div>
        <n-spin :show="groupLoading">
          <div v-if="groups.length">
            <div
              v-for="g in groups"
              :key="g.id"
              class="flex items-center justify-between rounded border border-gray-200 px-3 py-2 mb-2"
            >
              <div>
                <div class="font-medium">{{ g.name }}</div>
                <div v-if="g.description" class="text-xs text-gray-500">{{ g.description }}</div>
              </div>
              <n-space size="small">
                <n-tooltip trigger="hover">
                  <template #trigger>
                    <n-button
                      v-access="'command:group:update'"
                      text
                      size="small"
                      @click="openEditGroup(g)"
                    >
                      <template #icon><n-icon><EditIcon /></n-icon></template>
                    </n-button>
                  </template>
                  编辑
                </n-tooltip>
                <n-tooltip trigger="hover">
                  <template #trigger>
                    <n-button
                      v-access="'command:group:delete'"
                      text
                      size="small"
                      type="error"
                      @click="handleDeleteGroup(g)"
                    >
                      <template #icon><n-icon><DeleteIcon /></n-icon></template>
                    </n-button>
                  </template>
                  删除
                </n-tooltip>
              </n-space>
            </div>
          </div>
          <n-empty v-else description="暂无分组" />
        </n-spin>
      </n-drawer-content>
    </n-drawer>

    <!-- 分组新增/编辑 Modal -->
    <n-modal
      v-model:show="groupFormVisible"
      :title="groupEditingId != null ? '编辑分组' : '新增分组'"
      preset="dialog"
      positive-text="确定"
      negative-text="取消"
      :positive-button-props="{ loading: groupSubmitting, type: 'primary' }"
      :style="{ width: '480px' }"
      :closable="true"
      :mask-closable="false"
      @positive-click="handleSubmitGroup"
      @negative-click="() => (groupFormVisible = false)"
    >
      <n-form ref="groupFormRef" :model="groupFormState" label-placement="top">
        <n-form-item
          label="分组名称"
          path="name"
          :rule="{ required: true, message: '请输入分组名称' }"
        >
          <n-input v-model:value="groupFormState.name" />
        </n-form-item>
        <n-form-item label="描述" path="description">
          <n-input
            v-model:value="groupFormState.description"
            type="textarea"
            :rows="2"
          />
        </n-form-item>
        <n-form-item label="排序" path="sort">
          <n-input-number v-model:value="groupFormState.sort" :min="0" style="width: 100%" />
        </n-form-item>
        <n-form-item label="状态" path="status">
          <n-select v-model:value="groupFormState.status" :options="[
            { label: '启用', value: 1 },
            { label: '禁用', value: 0 },
          ]" />
        </n-form-item>
      </n-form>
    </n-modal>

    <!-- 命令新增/编辑 Modal -->
    <n-modal
      v-model:show="cmdFormVisible"
      :title="cmdEditingId != null ? '编辑命令' : '新增命令'"
      preset="dialog"
      positive-text="确定"
      negative-text="取消"
      :positive-button-props="{ loading: cmdSubmitting, type: 'primary' }"
      :style="{ width: '640px' }"
      :closable="true"
      :mask-closable="false"
      @positive-click="handleSubmitCmd"
      @negative-click="() => (cmdFormVisible = false)"
    >
      <n-form ref="cmdFormRef" :model="cmdFormState" label-placement="top">
        <n-form-item
          label="所属分组"
          path="groupId"
          :rule="{ required: true, message: '请选择所属分组' }"
        >
          <n-tree-select
            v-model:value="cmdFormState.groupId"
            :options="groupTreeOptions"
            default-expand-all
            placeholder="请选择分组"
            clearable
            filterable
          />
        </n-form-item>
        <n-form-item
          label="命令名称"
          path="name"
          :rule="{ required: true, message: '请输入命令名称' }"
        >
          <n-input v-model:value="cmdFormState.name" />
        </n-form-item>
        <n-form-item
          label="命令内容"
          path="content"
          :rule="{ required: true, message: '请输入命令内容（可多行）' }"
        >
          <n-input
            v-model:value="cmdFormState.content"
            type="textarea"
            :rows="6"
            placeholder="支持多行，将逐行执行"
          />
        </n-form-item>
        <n-form-item label="排序" path="sort">
          <n-input-number v-model:value="cmdFormState.sort" :min="0" style="width: 100%" />
        </n-form-item>
        <n-form-item label="状态" path="status">
          <n-select v-model:value="cmdFormState.status" :options="[
            { label: '启用', value: 1 },
            { label: '禁用', value: 0 },
          ]" />
        </n-form-item>
      </n-form>
    </n-modal>
  </div>
</template>
