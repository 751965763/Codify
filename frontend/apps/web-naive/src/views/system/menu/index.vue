<script setup lang="ts">
defineOptions({ name: 'SystemMenu' });
/**
 * 菜单管理页（V8 新增）。
 *
 * <p>左侧 n-tree 占满页面，展示模块→菜单两级树；节点右侧图标支持新增子菜单/编辑/删除；
 * 新增/编辑弹窗；删除二次确认含级联提示。
 */
import { computed, h, onDeactivated, reactive, ref, watch } from 'vue';
import type { FormInst } from 'naive-ui';
import { NButton, NIcon, NSpace, NTag, useDialog, useMessage } from 'naive-ui';
import type { SysMenuDTO, SysMenuCreateRequest, SysMenuUpdateRequest } from '#/api/system/menu';
import { getMenuTree, createMenu, updateMenu, deleteMenu } from '#/api/system/menu';
import {
  AddIcon, EditIcon, DeleteIcon, FolderIcon,
  AppstoreIcon, ApiIcon, BankIcon, BarChartIcon, BellIcon, BookIcon, BuildIcon, BulbIcon,
  CalendarIcon, CameraIcon, CarIcon, CloudIcon, ClusterIcon, CodeIcon, CompassIcon, ControlIcon,
  CrownIcon, CustomerServiceIcon, DashboardIcon, DatabaseIcon, DesktopIcon, ExperimentIcon,
  FileIcon, FireIcon, FlagIcon, FrownIcon, GiftIcon, GlobalIcon, HeartIcon, HomeIcon,
  KeyIcon, LaptopIcon, LayoutIcon, LikeIcon, LineChartIcon, LinkIcon, LockIcon, MailIcon,
  MessageIcon, MobileIcon, MonitorIcon, NotificationIcon, PieChartIcon, ProfileIcon,
  ProjectIcon, ReadIcon, RocketIcon, SafetyIcon, SaveIcon, SearchIcon, SecurityScanIcon,
  SettingIcon, ShopIcon, SkinIcon, SmileIcon, SolutionIcon, StarIcon, SwitcherIcon, TableIcon,
  TagIcon, UsersIcon, ThunderboltIcon, ToolIcon, TrophyIcon, UngroupIcon, UnlockIcon, UserIcon,
  VideoCameraIcon, WalletIcon, WifiIcon, WindowsIcon,
} from '../../shellforge/icons';
import type { Component } from 'vue';

const message = useMessage();
const dialog = useDialog();

// ---- Icon name list (used as string identifiers in dropdown) ----
const iconNames: string[] = [
  'AppstoreOutlined', 'ApiOutlined', 'BankOutlined', 'BarChartOutlined',
  'BellOutlined', 'BookOutlined', 'BuildOutlined', 'BulbOutlined',
  'CalendarOutlined', 'CameraOutlined', 'CarOutlined', 'CloudOutlined',
  'ClusterOutlined', 'CodeOutlined', 'CompassOutlined', 'ControlOutlined',
  'CrownOutlined', 'CustomerServiceOutlined', 'DashboardOutlined',
  'DatabaseOutlined', 'DesktopOutlined', 'ExperimentOutlined',
  'FileOutlined', 'FireOutlined', 'FlagOutlined', 'FrownOutlined',
  'GiftOutlined', 'GlobalOutlined', 'HeartOutlined', 'HomeOutlined',
  'KeyOutlined', 'LaptopOutlined', 'LayoutOutlined', 'LikeOutlined',
  'LineChartOutlined', 'LinkOutlined', 'LockOutlined', 'MailOutlined',
  'MessageOutlined', 'MobileOutlined', 'MonitorOutlined',
  'NotificationOutlined', 'PieChartOutlined', 'ProfileOutlined',
  'ProjectOutlined', 'ReadOutlined', 'RocketOutlined', 'SafetyOutlined',
  'SaveOutlined', 'SearchOutlined', 'SecurityScanOutlined',
  'SettingOutlined', 'ShopOutlined', 'SkinOutlined', 'SmileOutlined',
  'SolutionOutlined', 'StarOutlined', 'SwitcherOutlined', 'TableOutlined',
  'TagOutlined', 'TeamOutlined', 'ThunderboltOutlined', 'ToolOutlined',
  'TrophyOutlined', 'UngroupOutlined', 'UnlockOutlined', 'UserOutlined',
  'VideoCameraOutlined', 'WalletOutlined', 'WifiOutlined', 'WindowsOutlined',
];

/** 图标下拉选项 */
const iconOptions = iconNames.map((name) => ({
  label: name,
  value: name,
}));

/** 状态下拉选项 */
const statusOptions = [
  { label: '启用', value: 1 },
  { label: '禁用', value: 0 },
];

// ---- 状态 ----
const loading = ref(false);
const treeData = ref<any[]>([]);
const selectedNode = ref<SysMenuDTO | null>(null);
const selectedKeys = ref<string[]>([]);
const expandedKeys = ref<string[]>([]);

// ---- 树数据变化后自动展开所有非叶子节点 ----
function expandAll(nodes: any[] = treeData.value, collector: string[] = []) {
  for (const node of nodes) {
    if (!node.isLeaf && node.children?.length) {
      collector.push(node.key);
      expandAll(node.children, collector);
    }
  }
  return collector;
}

watch(
  treeData,
  (val) => {
    expandedKeys.value = expandAll(val);
  },
  { immediate: true, deep: true },
);

// ---- 将 SysMenuDTO 转为 n-tree 节点 ----
function toTreeNode(item: SysMenuDTO): any {
  // 后端模块节点的 parentId 被 @JsonInclude(NON_NULL) 省略，前端收到 undefined
  const isModule = (item.parentId ?? 0) === 0;
  return {
    key: String(item.id),
    label: isModule ? (item.moduleName || '未命名模块') : (item.menuName || '未命名菜单'),
    icon: isModule
      ? (iconNames.includes(item.moduleIcon || '') ? item.moduleIcon : 'AppstoreOutlined')
      : undefined,
    isModule,
    isLeaf: !isModule, // 菜单节点无子节点
    raw: item,
    children: (item.children ?? []).map(toTreeNode),
  };
}

// ---- 加载菜单树 ----
async function loadTree() {
  loading.value = true;
  try {
    const list = await getMenuTree();
    treeData.value = (list ?? []).map(toTreeNode);
  } catch {
    treeData.value = [];
  } finally {
    loading.value = false;
  }
}

// ---- 树节点选中 ----
function handleSelect(keys: Array<string | number>, _options: any[], meta: any) {
  selectedKeys.value = keys.map(String);
  const node = meta?.node?.raw as SysMenuDTO | undefined;
  selectedNode.value = node ?? null;
}

// ---- n-tree 自定义渲染：前缀图标 ----
function renderPrefix({ option }: { option: any }) {
  const iconComp = option.isModule ? (renderIcon(option.icon) || FolderIcon) : FolderIcon;
  return h(NIcon, null, () => h(iconComp));
}

// ---- n-tree 自定义渲染：标签（含模块/菜单标识 + 路由/组件） ----
function renderLabel({ option }: { option: any }) {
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
    !option.isModule
      ? h(
          'span',
          { class: 'truncate text-xs text-gray-400' },
          () =>
            `路由: ${option.raw?.menuPath || '—'} | 组件: ${option.raw?.component || '—'}`,
        )
      : null,
  ]);
}

// ---- n-tree 自定义渲染：节点右侧操作图标（新增/编辑/删除） ----
function renderSuffix({ option }: { option: any }) {
  const raw = option.raw as SysMenuDTO | undefined;
  if (!raw) return null;

  const actions: any[] = [];

  // 模块节点：额外展示「新增子菜单」图标
  if (option.isModule) {
    actions.push(
      h(
        NButton,
        {
          text: true,
          size: 'tiny',
          type: 'primary',
          title: '新增子菜单',
          onClick: (e: MouseEvent) => {
            e.stopPropagation();
            openCreateMenu(option.raw);
          },
        },
        { default: () => h(NIcon, null, () => h(AddIcon)) },
      ),
    );
  }

  // 编辑图标（模块/菜单均展示）
  actions.push(
    h(
      NButton,
      {
        text: true,
        type: 'primary',
        size: 'tiny',
        title: '编辑',
        onClick: (e: MouseEvent) => {
          e.stopPropagation();
          openEdit(option.raw);
        },
      },
      { default: () => h(NIcon, null, () => h(EditIcon)) },
    ),
  );

  // 删除图标（模块/菜单均展示）
  actions.push(
    h(
      NButton,
      {
        text: true,
        size: 'tiny',
        type: 'error',
        title: '删除',
        onClick: (e: MouseEvent) => {
          e.stopPropagation();
          handleDelete(option.raw);
        },
      },
      { default: () => h(NIcon, null, () => h(DeleteIcon)) },
    ),
  );

  return h(NSpace, { size: 2, align: 'center' }, () => actions);
}

// ---- 根据选中节点计算父模块选项（供新增菜单时选择 parent_id） ----
const parentModuleOptions = computed(() => {
  const modules: { label: string; value: number }[] = [];
  function walk(nodes: any[]) {
    for (const n of nodes) {
      if (n.isModule) {
        modules.push({ label: n.label, value: Number(n.key) });
        walk(n.children ?? []);
      }
    }
  }
  walk(treeData.value);
  return modules;
});

// ---- 当前选中节点是否为模块节点 ----
const isSelectedModule = computed(() => {
  if (!selectedNode.value) return false;
  return selectedNode.value.parentId === 0 || selectedNode.value.parentId === null;
});

// ---- 新增/编辑弹窗 ----
const formVisible = ref(false);
const editingId = ref<number | null>(null);
const formMode = ref<'module' | 'menu'>('module');
const submitting = ref(false);
const formRef = ref<FormInst | null>(null);

const formState = reactive<SysMenuCreateRequest & { id?: number }>({
  id: undefined,
  moduleName: '',
  moduleIcon: '',
  menuName: '',
  menuPath: '',
  component: '',
  parentId: 0,
  sort: 0,
  status: 1,
});

function resetForm() {
  Object.assign(formState, {
    id: undefined,
    moduleName: '',
    moduleIcon: '',
    menuName: '',
    menuPath: '',
    component: '',
    parentId: 0,
    sort: 0,
    status: 1,
  });
  formRef.value?.restoreValidation();
}

/** 新增模块 */
function openCreateModule() {
  editingId.value = null;
  formMode.value = 'module';
  resetForm();
  formVisible.value = true;
}

/** 在指定模块下新增子菜单 */
function openCreateMenu(parent?: SysMenuDTO) {
  editingId.value = null;
  formMode.value = 'menu';
  resetForm();
  if (parent) {
    formState.parentId = parent.id;
  }
  formVisible.value = true;
}

/** 编辑节点（优先使用传入节点，否则使用当前选中节点） */
function openEdit(node?: SysMenuDTO) {
  const target = node ?? selectedNode.value;
  if (!target) {
    message.warning('请先在左侧树中选择一个节点');
    return;
  }
  editingId.value = target.id;
  const isModule = target.parentId === 0 || target.parentId === null;
  formMode.value = isModule ? 'module' : 'menu';
  Object.assign(formState, {
    id: target.id,
    moduleName: target.moduleName ?? '',
    moduleIcon: target.moduleIcon ?? '',
    menuName: target.menuName ?? '',
    menuPath: target.menuPath ?? '',
    component: target.component ?? '',
    parentId: target.parentId ?? 0,
    sort: target.sort,
    status: target.status,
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
      const payload: SysMenuUpdateRequest = {};
      if (formMode.value === 'module') {
        payload.moduleName = formState.moduleName;
        payload.moduleIcon = formState.moduleIcon || undefined;
      } else {
        payload.menuName = formState.menuName;
        payload.menuPath = formState.menuPath;
        payload.component = formState.component || undefined;
      }
      payload.sort = formState.sort;
      payload.status = formState.status;
      await updateMenu(editingId.value, payload);
      message.success('已更新');
    } else {
      const payload: SysMenuCreateRequest = {
        parentId: formState.parentId,
        sort: formState.sort,
        status: formState.status,
      };
      if (formMode.value === 'module') {
        payload.moduleName = formState.moduleName;
        payload.moduleIcon = formState.moduleIcon || undefined;
      } else {
        payload.menuName = formState.menuName;
        payload.menuPath = formState.menuPath;
        payload.component = formState.component || undefined;
      }
      await createMenu(payload);
      message.success('已创建');
    }
    formVisible.value = false;
    // 重新加载树并尝试保持选中
    const currentId = editingId.value ?? undefined;
    await loadTree();
    if (currentId) {
      selectedKeys.value = [String(currentId)];
    }
  } catch {
    return false;
  } finally {
    submitting.value = false;
  }
  return false;
}

// ---- 删除 ----
function countDescendants(node: SysMenuDTO): number {
  let count = 0;
  if (node.children) {
    count += node.children.length;
    for (const child of node.children) {
      count += countDescendants(child);
    }
  }
  return count;
}

function handleDelete(node?: SysMenuDTO) {
  const target = node ?? selectedNode.value;
  if (!target) {
    message.warning('请先在左侧树中选择一个节点');
    return;
  }
  const isModule = target.parentId === 0 || target.parentId === null;
  const childCount = countDescendants(target);

  let content: string;
  if (isModule && childCount > 0) {
    content = `模块「${target.moduleName || '未命名'}」下有 ${childCount} 个子菜单，删除模块将级联删除所有子菜单及其按钮权限。确定删除吗？`;
  } else if (isModule) {
    content = `确定要删除模块「${target.moduleName || '未命名'}」吗？`;
  } else {
    content = `确定要删除菜单「${target.menuName || '未命名'}」吗？删除菜单将同时级联删除其下所有按钮权限。`;
  }

  dialog.warning({
    title: '确认删除',
    content,
    positiveText: '删除',
    negativeText: '取消',
    async onPositiveClick() {
      await deleteMenu(target.id);
      message.success('已删除');
      selectedNode.value = null;
      loadTree();
    },
  });
}

// ---- Icon map: string name → naive-icon compatible component ----
const iconMap: Record<string, Component> = {
  'AppstoreOutlined': AppstoreIcon, 'ApiOutlined': ApiIcon, 'BankOutlined': BankIcon,
  'BarChartOutlined': BarChartIcon, 'BellOutlined': BellIcon, 'BookOutlined': BookIcon,
  'BuildOutlined': BuildIcon, 'BulbOutlined': BulbIcon, 'CalendarOutlined': CalendarIcon,
  'CameraOutlined': CameraIcon, 'CarOutlined': CarIcon, 'CloudOutlined': CloudIcon,
  'ClusterOutlined': ClusterIcon, 'CodeOutlined': CodeIcon, 'CompassOutlined': CompassIcon,
  'ControlOutlined': ControlIcon, 'CrownOutlined': CrownIcon,
  'CustomerServiceOutlined': CustomerServiceIcon, 'DashboardOutlined': DashboardIcon,
  'DatabaseOutlined': DatabaseIcon, 'DesktopOutlined': DesktopIcon,
  'ExperimentOutlined': ExperimentIcon, 'FileOutlined': FileIcon, 'FireOutlined': FireIcon,
  'FlagOutlined': FlagIcon, 'FrownOutlined': FrownIcon, 'GiftOutlined': GiftIcon,
  'GlobalOutlined': GlobalIcon, 'HeartOutlined': HeartIcon, 'HomeOutlined': HomeIcon,
  'KeyOutlined': KeyIcon, 'LaptopOutlined': LaptopIcon, 'LayoutOutlined': LayoutIcon,
  'LikeOutlined': LikeIcon, 'LineChartOutlined': LineChartIcon, 'LinkOutlined': LinkIcon,
  'LockOutlined': LockIcon, 'MailOutlined': MailIcon, 'MessageOutlined': MessageIcon,
  'MobileOutlined': MobileIcon, 'MonitorOutlined': MonitorIcon,
  'NotificationOutlined': NotificationIcon, 'PieChartOutlined': PieChartIcon,
  'ProfileOutlined': ProfileIcon, 'ProjectOutlined': ProjectIcon, 'ReadOutlined': ReadIcon,
  'RocketOutlined': RocketIcon, 'SafetyOutlined': SafetyIcon, 'SaveOutlined': SaveIcon,
  'SearchOutlined': SearchIcon, 'SecurityScanOutlined': SecurityScanIcon,
  'SettingOutlined': SettingIcon, 'ShopOutlined': ShopIcon, 'SkinOutlined': SkinIcon,
  'SmileOutlined': SmileIcon, 'SolutionOutlined': SolutionIcon, 'StarOutlined': StarIcon,
  'SwitcherOutlined': SwitcherIcon, 'TableOutlined': TableIcon, 'TagOutlined': TagIcon,
  'TeamOutlined': UsersIcon, 'ThunderboltOutlined': ThunderboltIcon,
  'ToolOutlined': ToolIcon, 'TrophyOutlined': TrophyIcon, 'UngroupOutlined': UngroupIcon,
  'UnlockOutlined': UnlockIcon, 'UserOutlined': UserIcon,
  'VideoCameraOutlined': VideoCameraIcon, 'WalletOutlined': WalletIcon,
  'WifiOutlined': WifiIcon, 'WindowsOutlined': WindowsIcon,
};

// ---- 动态渲染图标 ----
function renderIcon(iconName?: string) {
  if (!iconName || !(iconName in iconMap)) return null;
  return iconMap[iconName];
}

// 初始化（setup 顶层直接调用，避免 KeepAlive 下 onMounted 首次挂载时机问题）
loadTree();

// 离开页面时关闭弹窗，避免 KeepAlive 缓存残留状态
onDeactivated(() => {
  formVisible.value = false;
});
</script>

<template>
  <div class="h-full p-4">
    <!-- ==================== 左侧：菜单树（占满页面） ==================== -->
    <div class="flex h-full flex-1 flex-col overflow-hidden rounded border border-gray-200">
      <div class="flex items-center justify-between border-b border-gray-200 px-3 py-2">
        <span class="font-medium">菜单管理</span>
        <n-space size="small">
          <n-tooltip>
            <template #trigger>
              <n-button
                v-access="'menu:add'"
                text
                size="small"
                @click="openCreateModule"
              >
                <template #icon><n-icon><AddIcon /></n-icon></template>
              </n-button>
            </template>
            新增模块
          </n-tooltip>
        </n-space>
      </div>

      <n-spin :show="loading" class="flex-1 overflow-auto px-2 py-2">
        <n-tree
          v-if="treeData.length"
          :data="treeData"
          :selected-keys="selectedKeys"
          :expanded-keys="expandedKeys"
          :render-prefix="renderPrefix"
          :render-label="renderLabel"
          :render-suffix="renderSuffix"
          default-expand-all
          block-line
          expand-on-click
          selectable
          @update:selected-keys="handleSelect"
          @update:expanded-keys="(v: string[]) => (expandedKeys = v)"
        />
        <n-empty v-else description="暂无菜单数据" />
      </n-spin>
    </div>

    <!-- ==================== 新增/编辑弹窗 ==================== -->
    <n-modal
      v-model:show="formVisible"
      :title="
        editingId
          ? `编辑${formMode === 'module' ? '模块' : '菜单'}`
          : `新增${formMode === 'module' ? '模块' : '菜单'}`
      "
      preset="dialog"
      positive-text="确定"
      negative-text="取消"
      :positive-button-props="{ loading: submitting, type: 'primary' }"
      :style="{ width: '520px' }"

      :closable="true"
      :mask-closable="false"
      @positive-click="handleSubmit"
      @negative-click="() => (formVisible = false)"
    >
      <n-form ref="formRef" :model="formState" label-placement="top">
        <!-- 模块字段 -->
        <template v-if="formMode === 'module'">
          <n-form-item
            label="模块名称"
            path="moduleName"
            :rule="{ required: true, message: '请输入模块名称' }"
          >
            <n-input v-model:value="formState.moduleName" placeholder="如：系统管理" />
          </n-form-item>
          <n-form-item label="模块图标" path="moduleIcon">
            <n-select
              v-model:value="formState.moduleIcon"
              :options="iconOptions"
              show-search
              clearable
              placeholder="选择图标（可搜索）"
              style="width: 100%"
            >
              <template #option="{ label, value }">
                <span class="flex items-center gap-2">
                  <span class="text-xs">{{ value }}</span>
                  <span>{{ label }}</span>
                </span>
              </template>
            </n-select>
          </n-form-item>
        </template>

        <!-- 菜单字段 -->
        <template v-else>
          <n-form-item
            label="菜单名称"
            path="menuName"
            :rule="{ required: true, message: '请输入菜单名称' }"
          >
            <n-input v-model:value="formState.menuName" placeholder="如：用户管理" />
          </n-form-item>
          <n-form-item
            label="路由路径"
            path="menuPath"
            :rule="{ required: true, message: '请输入路由路径' }"
          >
            <n-input v-model:value="formState.menuPath" placeholder="如：/system/user" />
          </n-form-item>
          <n-form-item label="前端组件路径" path="component">
            <n-input
              v-model:value="formState.component"
              placeholder="如：system/user/index（相对 views/，留空则不设组件）"
            />
          </n-form-item>
          <n-form-item
            label="所属模块"
            path="parentId"
            :rule="{ required: true, message: '请选择所属模块' }"
          >
            <n-select
              v-model:value="formState.parentId"
              :options="parentModuleOptions"
              :disabled="!!editingId"
              placeholder="请选择所属模块"
              style="width: 100%"
            />
          </n-form-item>
        </template>

        <!-- 公共字段 -->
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
