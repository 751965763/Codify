<script setup lang="ts">
/**
 * 角色权限分配弹窗。
 *
 * 通信约定（对齐 RoleFormModal）：
 * - props.open  控制弹窗显隐
 * - props.role  当前操作的角色
 * - emit('update:open', false)  关闭弹窗
 * - emit('saved')               保存成功后通知父组件刷新列表
 *
 * 使用 n-tree（非 n-tree-select）：
 * - n-tree-select 是下拉选择器，弹窗内树展开/勾选交互有已知问题
 * - n-tree 始终可见，展开和勾选都更可控，更适合权限分配场景
 */
defineOptions({ name: 'RolePermModal' });
import { ref, watch } from 'vue';
import { useMessage } from 'naive-ui';
import type { TreeOption } from 'naive-ui';
import { assignRolePermissions } from '#/api/system/role';
import type { RoleDTO } from '#/api/system/role';
import { listPermissions } from '#/api/system/permission';
import type { PermissionDTO } from '#/api/system/permission';

const message = useMessage();

const props = defineProps<{
  open: boolean;
  role: RoleDTO | null;
}>();

const emit = defineEmits<{
  (e: 'update:open', value: boolean): void;
  (e: 'saved'): void;
}>();

const submitting = ref(false);

// n-tree 使用 key 字段（string），checked-keys 和 expanded-keys 均为受控
const checkedKeys = ref<string[]>([]);
const expandedKeys = ref<string[]>([]);
const treeData = ref<TreeOption[]>([]);

async function loadPermissions() {
  try {
    const list = (await listPermissions()) ?? [];
    const grouped = new Map<number, { menuName: string; children: TreeOption[] }>();
    list.forEach((p: PermissionDTO) => {
      const node: TreeOption = {
        label: `${p.name} (${p.code})`,
        key: String(p.id),
      };
      const group = grouped.get(p.menuId);
      if (group) {
        group.children.push(node);
      } else {
        grouped.set(p.menuId, {
          menuName: p.menuName || '未分组',
          children: [node],
        });
      }
    });
    treeData.value = Array.from(grouped.entries()).map(
      ([menuId, { menuName, children }]) => ({
        label: menuName,
        key: `menu_${menuId}`,
        children,
      }),
    );
    // 数据到达后展开全部菜单分组
    expandedKeys.value = treeData.value.map((o) => String(o.key));
  } catch {
    treeData.value = [];
    expandedKeys.value = [];
  }
}

// 弹窗打开时回显已选权限并加载权限列表
watch(
  () => props.open,
  (val) => {
    if (!val) return;
    checkedKeys.value = (props.role?.permissionIds ?? []).map(String);
    loadPermissions();
  },
);

async function handleAssignPerm() {
  if (props.role == null) return false;
  submitting.value = true;
  try {
    // 过滤掉菜单分组 key（'menu_' 前缀），其余为真正的权限 id，转 number 传给后端
    const realPermIds = checkedKeys.value
      .filter((id) => !String(id).startsWith('menu_'))
      .map((id) => Number(id));
    await assignRolePermissions(props.role.id, realPermIds);
    message.success('已分配');
    emit('update:open', false);
    emit('saved');
  } catch {
    return false;
  } finally {
    submitting.value = false;
  }
  return false;
}
</script>

<template>
  <n-modal
    :show="open"
    title="分配权限"
    preset="dialog"
    positive-text="保存"
    negative-text="取消"
    :positive-button-props="{ loading: submitting, type: 'primary' }"
    :style="{ width: '520px' }"
    :mask-closable="false"
    @update:show="(v: boolean) => emit('update:open', v)"
    @positive-click="handleAssignPerm"
  >
    <n-tree
      :data="treeData"
      :checked-keys="checkedKeys"
      :expanded-keys="expandedKeys"
      checkable
      cascade
      multiple
      block-line
      expand-on-click
      :style="{ maxHeight: '400px', overflow: 'auto', marginTop: '8px' }"
      @update:checked-keys="(keys: Array<string | number>) => (checkedKeys = keys.map(String))"
      @update:expanded-keys="(keys: Array<string | number>) => (expandedKeys = keys.map(String))"
    />
    <div v-if="treeData.length === 0" style="padding: 16px; text-align: center; color: #999">
      暂无权限数据
    </div>
  </n-modal>
</template>
