<script setup lang="ts">
defineOptions({ name: 'Hosts' });
import { computed, h, onMounted, reactive, ref, resolveDirective, withDirectives } from 'vue';
import { useRouter } from 'vue-router';
import { openRouteInNewWindow } from '@vben/utils';
// naive-ui 组件（NButton/NIcon/NDataTable 等）统一由 vite.config.ts 中的
// unplugin-vue-components + NaiveUiResolver 在模板 <n-xxx> 处自动按需解析
import { NButton, NIcon, NSpace, NTag, NTooltip, useDialog, useMessage } from 'naive-ui';
import { hostApi, type HostDTO } from '#/api/shellforge/host';
import {
  hostGroupApi,
  type HostGroupDTO,
  type HostGroupCreateRequest,
  type HostGroupUpdateRequest,
} from '#/api/shellforge/host-group';
import { exportTable } from '#/utils/export';
import dayjs from 'dayjs';
import HostFormModal from './form-modal.vue';
import {
  AddIcon, EditIcon, DeleteIcon, SearchIcon, TerminalIcon,
  FolderIcon, GridIcon, ListIcon,
} from '../icons';

const accessDirective = resolveDirective('access');

const router = useRouter();
const dialog = useDialog();
const message = useMessage();

const loading = ref(false);
const keyword = ref('');
const data = ref<HostDTO[]>([]);
const formModalVisible = ref(false);
const editingHost = ref<HostDTO | null>(null);

// view mode toggle (list / card), persisted to localStorage, default card
const viewMode = ref<'list' | 'card'>(
  (localStorage.getItem('shellforge-host-view-mode') as 'list' | 'card') || 'card',
);

function setViewMode(mode: 'list' | 'card') {
  viewMode.value = mode;
  localStorage.setItem('shellforge-host-view-mode', mode);
}

async function loadHosts() {
  loading.value = true;
  try {
    const list = await hostApi.listHosts();
    data.value = list ?? [];
  } catch {
    // error handled by request interceptor
  } finally {
    loading.value = false;
  }
}

// ===================== 主机分组（顶部下拉） =====================
const groupTree = ref<HostGroupDTO[]>([]);
const groupNameMap = ref<Record<number, string>>({});
/** currently selected group ID; null means all hosts */
const selectedGroupId = ref<number | null>(null);

function collectNameMap(list: HostGroupDTO[], map: Record<number, string>) {
  list.forEach((g) => {
    map[g.id] = g.name;
    if (g.children && g.children.length) {
      collectNameMap(g.children, map);
    }
  });
}

/** 展平分组树为带深度的列表（用于 Drawer 中展示） */
interface FlatGroupItem {
  id: number;
  name: string;
  depth: number;
  raw: HostGroupDTO;
}

const flatGroupList = computed(() => {
  const result: FlatGroupItem[] = [];
  function walk(list: HostGroupDTO[], depth: number) {
    list.forEach((g) => {
      result.push({ id: g.id, name: g.name, depth, raw: g });
      if (g.children && g.children.length) {
        walk(g.children, depth + 1);
      }
    });
  }
  walk(groupTree.value, 0);
  return result;
});
const groupSelectOptions = computed(() => {
  const opts: { label: string; value: number }[] = [];
  function walk(list: HostGroupDTO[], prefix: string) {
    list.forEach((g) => {
      opts.push({ label: prefix + g.name, value: g.id });
      if (g.children && g.children.length) {
        walk(g.children, prefix + '— ');
      }
    });
  }
  walk(groupTree.value, '');
  return opts;
});

function toTreeNodes(list: HostGroupDTO[]): any[] {
  return (list ?? []).map((g) => ({
    key: g.id,
    label: g.name,
    raw: g,
    children: toTreeNodes(g.children ?? []),
  }));
}

async function loadGroups() {
  try {
    const tree = await hostGroupApi.hostGroupTree();
    groupTree.value = tree ?? [];
    const map: Record<number, string> = {};
    collectNameMap(tree ?? [], map);
    groupNameMap.value = map;
  } catch {
    // interceptor handles
  }
}

function collectAll(list: HostGroupDTO[], acc: Set<number>) {
  list.forEach((g) => {
    acc.add(g.id);
    if (g.children && g.children.length) {
      collectAll(g.children, acc);
    }
  });
}

function collectDescendantIds(
  list: HostGroupDTO[],
  targetId: number,
  acc: Set<number>,
) {
  for (const g of list) {
    if (g.id === targetId) {
      collectAll([g], acc);
      return;
    }
    if (g.children && g.children.length) {
      collectDescendantIds(g.children, targetId, acc);
    }
  }
}

const dataSource = computed(() => {
  let list = data.value;
  if (selectedGroupId.value != null) {
    const ids = new Set<number>();
    collectDescendantIds(groupTree.value, selectedGroupId.value, ids);
    list = list.filter((h) => h.groupId != null && ids.has(h.groupId));
  }
  const kw = keyword.value.trim().toLowerCase();
  if (kw) {
    list = list.filter(
      (h) =>
        h.ip.toLowerCase().includes(kw) ||
        (h.name ?? '').toLowerCase().includes(kw),
    );
  }
  return list;
});

// ===================== 主机分组管理 Drawer =====================
const groupDrawerVisible = ref(false);

function openGroupDrawer() {
  groupDrawerVisible.value = true;
}

// 分组增删改（在 Drawer 内）
const groupFormVisible = ref(false);
const groupEditingId = ref<number | null>(null);
const groupSubmitting = ref(false);
const groupFormRef = ref<any>(null);
const groupFormState = reactive<HostGroupCreateRequest & { id?: number }>({
  id: undefined,
  name: '',
  description: '',
  parentId: null,
  sort: 0,
  status: 1,
});

function resetGroupForm() {
  Object.assign(groupFormState, {
    id: undefined,
    name: '',
    description: '',
    parentId: null,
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

function openAddChildGroup(parent: HostGroupDTO) {
  groupEditingId.value = null;
  resetGroupForm();
  groupFormState.parentId = parent.id;
  groupFormVisible.value = true;
}

function openEditGroup(record: HostGroupDTO) {
  groupEditingId.value = record.id;
  Object.assign(groupFormState, {
    id: record.id,
    name: record.name,
    description: record.description ?? '',
    parentId: record.parentId ?? null,
    sort: record.sort ?? 0,
    status: record.status ?? 1,
  });
  groupFormVisible.value = true;
}

async function handleSubmitGroup() {
  if (!groupFormState.name) {
    message.warning('请输入分组名称');
    return false;
  }
  groupSubmitting.value = true;
  try {
    if (groupEditingId.value != null) {
      const payload: HostGroupUpdateRequest = {
        name: groupFormState.name,
        description: groupFormState.description || undefined,
        parentId: groupFormState.parentId,
        sort: groupFormState.sort,
        status: groupFormState.status,
      };
      await hostGroupApi.updateHostGroup(groupEditingId.value, payload);
      message.success('已更新');
    } else {
      const payload: HostGroupCreateRequest = {
        name: groupFormState.name,
        description: groupFormState.description || undefined,
        parentId: groupFormState.parentId,
        sort: groupFormState.sort,
        status: groupFormState.status,
      };
      await hostGroupApi.createHostGroup(payload);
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

function handleDeleteGroup(record: HostGroupDTO) {
  dialog.warning({
    title: '确认删除分组',
    content: `确定要删除分组「${record.name}」吗？若分组下仍有子分组或主机，请先迁移/清空后再删除。`,
    positiveText: '删除',
    negativeText: '取消',
    onPositiveClick: async () => {
      await hostGroupApi.deleteHostGroup(record.id);
      message.success('已删除');
      if (selectedGroupId.value === record.id) {
        selectedGroupId.value = null;
      }
      await loadGroups();
    },
  });
}

// ===================== 主机操作 =====================
function openCreate() {
  editingHost.value = null;
  formModalVisible.value = true;
}

function openEdit(record: HostDTO) {
  editingHost.value = record;
  formModalVisible.value = true;
}

function openTerminal(record: HostDTO) {
  // 终端管理页面已配置为在新窗口打开全屏布局，此处同步使用新窗口
  openRouteInNewWindow(`/terminal-manage?hostId=${record.id}`);
}

function handleDelete(record: HostDTO) {
  dialog.warning({
    title: '确认删除',
    content: `确定要删除主机「${record.name || record.ip}」吗？`,
    positiveText: '删除',
    negativeText: '取消',
    onPositiveClick: async () => {
      await hostApi.deleteHost(record.id);
      message.success('已删除');
      await loadHosts();
    },
  });
}

function handleSaved() {
  formModalVisible.value = false;
  loadHosts();
}

async function handleExport() {
  try {
    const list = await hostApi.listHosts();
    const rows = list ?? [];
    exportTable<HostDTO>({
      filename: `主机列表_${dayjs().format('YYYYMMDD')}`,
      columns: [
        { title: '名称', dataIndex: 'name', formatter: (v) => v || '' },
        { title: 'IP', dataIndex: 'ip' },
        { title: '端口', dataIndex: 'port' },
        { title: '用户名', dataIndex: 'username' },
        {
          title: '认证方式',
          dataIndex: 'authType',
          formatter: (v) => (v === 'PASSWORD' ? '密码' : '私钥'),
        },
        { title: '所属分组', dataIndex: 'groupId', formatter: (v) => (v != null ? groupNameMap.value[v] || '' : '') },
        {
          title: '状态',
          dataIndex: 'enabled',
          formatter: (v) => (v ? '启用' : '禁用'),
        },
        {
          title: '创建时间',
          dataIndex: 'createdAt',
          formatter: (v) => (v ? dayjs(v).format('YYYY-MM-DD HH:mm:ss') : ''),
        },
      ],
      data: rows,
    });
    message.success('已导出');
  } catch {
    // interceptor handled
  }
}

const columns = [
  { title: '名称', key: 'name', width: 140, ellipsis: true, render: (row: HostDTO) => row.name || row.ip },
  { title: 'IP', key: 'ip', width: 140, ellipsis: true, sorter: (a: HostDTO, b: HostDTO) => (a.ip || '').localeCompare(b.ip || '') },
  { title: '端口', key: 'port', width: 80, align: 'center' as const, sorter: (a: HostDTO, b: HostDTO) => (a.port ?? 0) - (b.port ?? 0) },
  { title: '用户名', key: 'username', width: 110, ellipsis: true },
  {
    title: '认证方式',
    key: 'authType',
    width: 100,
    align: 'center' as const,
    render: (row: HostDTO) =>
      h(
        NTag,
        { type: row.authType === 'PASSWORD' ? 'info' : 'success', size: 'small' },
        () => (row.authType === 'PASSWORD' ? '密码' : '私钥'),
      ),
  },
  {
    title: '所属分组',
    key: 'group',
    width: 140,
    ellipsis: true,
    render: (row: HostDTO) =>
      row.groupId != null ? groupNameMap.value[row.groupId] || '—' : '—',
  },
  {
    title: '状态',
    key: 'enabled',
    width: 90,
    align: 'center' as const,
    render: (row: HostDTO) =>
      h(
        NTag,
        { type: row.enabled ? 'success' : 'error', size: 'small' },
        () => (row.enabled ? '启用' : '禁用'),
      ),
  },
  {
    title: '创建时间',
    key: 'createdAt',
    width: 170,
    align: 'center' as const,
    sorter: (a: HostDTO, b: HostDTO) => (a.createdAt || '').localeCompare(b.createdAt || ''),
    render: (row: HostDTO) =>
      row.createdAt ? dayjs(row.createdAt).format('YYYY-MM-DD HH:mm:ss') : '',
  },
  {
    title: '操作',
    key: 'action',
    width: 200,
    fixed: 'right' as const,
    render: (row: HostDTO) =>
      h(NSpace, { size: 'small' }, () => [
        h(
          NTooltip,
          { trigger: 'hover' },
          {
            trigger: () =>
              withDirectives(
                h(
                  NButton,
                  { text: true, type: 'primary', size: 'small', onClick: () => openTerminal(row) },
                  () => h(NIcon, null, () => h(TerminalIcon)),
                ),
                [[accessDirective, 'ssh:connect']],
              ),
            default: () => '打开终端',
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
                  { text: true, type: 'primary', size: 'small', onClick: () => openEdit(row) },
                  () => h(NIcon, null, () => h(EditIcon)),
                ),
                [[accessDirective, 'host:update']],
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
                  { text: true, size: 'small', type: 'error', onClick: () => handleDelete(row) },
                  () => h(NIcon, null, () => h(DeleteIcon)),
                ),
                [[accessDirective, 'host:delete']],
              ),
            default: () => '删除',
          },
        ),
      ]),
  },
];

onMounted(() => {
  loadGroups();
  loadHosts();
});
</script>

<template>
  <div class="flex h-full flex-col p-4">
    <!-- 顶部工具栏：分组筛选 + 搜索 + 视图切换 -->
    <div class="mb-4 flex flex-wrap items-center gap-3">
      <n-select
        v-model:value="selectedGroupId"
        :options="groupSelectOptions"
        placeholder="按分组筛选"
        clearable
        style="width: 200px"
      />
      <n-input
        v-model:value="keyword"
        placeholder="按 IP / 名称搜索"
        clearable
        style="width: 240px"
      >
        <template #prefix>
          <n-icon><SearchIcon /></n-icon>
        </template>
      </n-input>
      <n-button v-access="'host:add'" type="primary" @click="openCreate">
        新增主机
      </n-button>
      <n-button v-access="'host:export'" @click="handleExport">导出</n-button>
      <n-button @click="openGroupDrawer">
        <template #icon><n-icon><FolderIcon /></n-icon></template>
        主机分组管理
      </n-button>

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
      :columns="columns"
      :data="dataSource"
      :loading="loading"
      :row-key="(row: HostDTO) => row.id"
      :pagination="{ pageSize: 20, showSizePicker: true }"
      :scroll-x="1200"
      class="flex-1"
    />

    <!-- 卡片视图 -->
    <n-spin v-else :show="loading" class="flex-1 overflow-auto">
      <div v-if="dataSource.length" class="grid grid-cols-1 sm:grid-cols-2 md:grid-cols-3 lg:grid-cols-4 gap-4">
        <n-card
          v-for="host in dataSource"
          :key="host.id"
          hoverable
          size="small"
        >
          <template #header>
            <span class="truncate">{{ host.name || host.ip }}</span>
          </template>
          <template #header-extra>
            <n-tag :type="host.enabled ? 'success' : 'error'" size="small">
              {{ host.enabled ? '启用' : '禁用' }}
            </n-tag>
          </template>

          <n-descriptions :column="1" size="small" class="mb-3">
            <n-descriptions-item label="IP">
              <n-tag>{{ host.ip }}:{{ host.port }}</n-tag>
            </n-descriptions-item>
            <n-descriptions-item label="用户">
              {{ host.username }}
            </n-descriptions-item>
            <n-descriptions-item label="认证">
              <n-tag :type="host.authType === 'PASSWORD' ? 'info' : 'success'">
                {{ host.authType === 'PASSWORD' ? '密码' : '私钥' }}
              </n-tag>
            </n-descriptions-item>
            <n-descriptions-item v-if="host.groupId != null" label="分组">
              {{ groupNameMap[host.groupId] || '—' }}
            </n-descriptions-item>
          </n-descriptions>

          <div class="flex justify-end gap-1">
            <n-tooltip trigger="hover">
              <template #trigger>
                <n-button v-access="'ssh:connect'" text size="small" type="primary" @click="openTerminal(host)">
                  <template #icon><n-icon><TerminalIcon /></n-icon></template>
                </n-button>
              </template>
              打开终端
            </n-tooltip>
            <n-tooltip trigger="hover">
              <template #trigger>
                <n-button v-access="'host:update'" text size="small" type="primary" @click="openEdit(host)">
                  <template #icon><n-icon><EditIcon /></n-icon></template>
                </n-button>
              </template>
              编辑
            </n-tooltip>
            <n-tooltip trigger="hover">
              <template #trigger>
                <n-button v-access="'host:delete'" text size="small" type="error" @click="handleDelete(host)">
                  <template #icon><n-icon><DeleteIcon /></n-icon></template>
                </n-button>
              </template>
              删除
            </n-tooltip>
          </div>
        </n-card>
      </div>
      <n-empty v-else description="暂无主机" class="mt-16" />
    </n-spin>

    <!-- 主机分组管理 Drawer -->
    <n-drawer v-model:show="groupDrawerVisible" width="420px">
      <n-drawer-content title="主机分组管理" closable>
        <div class="mb-3 flex items-center gap-2">
          <n-button v-access="'host-group:add'" size="small" @click="openCreateGroup">
            <template #icon><n-icon><AddIcon /></n-icon></template>
            新增根分组
          </n-button>
        </div>
        <n-spin :show="loading">
          <div v-if="flatGroupList.length">
            <div
              v-for="item in flatGroupList"
              :key="item.id"
              :style="{ paddingLeft: item.depth * 20 + 'px' }"
              class="mb-1 flex items-center justify-between rounded border border-gray-200 px-3 py-2"
            >
              <span class="truncate text-sm">{{ item.name }}</span>
              <n-space size="small" @click.stop>
                <n-tooltip trigger="hover">
                  <template #trigger>
                    <n-button
                      v-access="'host-group:add'"
                      text
                      size="tiny"
                      @click="openAddChildGroup(item.raw)"
                    >
                      <template #icon><n-icon><AddIcon /></n-icon></template>
                    </n-button>
                  </template>
                  添加子分组
                </n-tooltip>
                <n-tooltip trigger="hover">
                  <template #trigger>
                    <n-button
                      v-access="'host-group:update'"
                      text
                      size="tiny"
                      @click="openEditGroup(item.raw)"
                    >
                      <template #icon><n-icon><EditIcon /></n-icon></template>
                    </n-button>
                  </template>
                  编辑
                </n-tooltip>
                <n-tooltip trigger="hover">
                  <template #trigger>
                    <n-button
                      v-access="'host-group:delete'"
                      text
                      size="tiny"
                      type="error"
                      @click="handleDeleteGroup(item.raw)"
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

        <!-- 分组新增/编辑 Modal（弹窗在 Drawer 内） -->
        <n-modal
          v-model:show="groupFormVisible"
          :title="groupEditingId != null ? '编辑分组' : '新增分组'"
          preset="dialog"
          positive-text="确定"
          negative-text="取消"
          :positive-button-props="{ loading: groupSubmitting, type: 'primary' }"
          :style="{ width: '520px' }"
    
          :closable="true"
          :mask-closable="false"
          @positive-click="handleSubmitGroup"
          @negative-click="() => (groupFormVisible = false)"
        >
          <n-form ref="groupFormRef" :model="groupFormState" label-placement="top">
            <n-form-item
              label="分组名称"
              path="name"
              :rule="{ required: true, message: '请输入分组名称', trigger: 'blur' }"
            >
              <n-input v-model:value="groupFormState.name" />
            </n-form-item>
            <n-form-item label="描述" path="description">
              <n-input v-model:value="groupFormState.description" type="textarea" :rows="2" />
            </n-form-item>
            <n-form-item label="父级分组" path="parentId">
              <n-tree-select
                v-model:value="groupFormState.parentId"
                :options="toTreeNodes(groupTree)"
                :default-expand-all="true"
                placeholder="可选，留空为顶级分组"
                clearable
                filterable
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
      </n-drawer-content>
    </n-drawer>

    <HostFormModal
      v-model:open="formModalVisible"
      :host="editingHost"
      @saved="handleSaved"
    />
  </div>
</template>
