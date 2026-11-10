<script setup lang="ts">
/**
 * 角色新增 / 编辑表单弹窗。
 *
 * 通信约定（对齐 host/form-modal.vue）：
 * - props.open  控制弹窗显隐
 * - props.role  null = 新增；非 null = 编辑（回填）
 * - emit('update:open', false)  关闭弹窗
 * - emit('saved')               保存成功后通知父组件刷新列表
 */
defineOptions({ name: 'RoleFormModal' });
import { computed, reactive, ref, watch } from 'vue';
import type { FormInst } from 'naive-ui';
import { useMessage } from 'naive-ui';
import { createRole, updateRole } from '#/api/system/role';
import type {
  RoleCreateRequest,
  RoleDTO,
  RoleUpdateRequest,
} from '#/api/system/role';

const message = useMessage();

const props = defineProps<{
  open: boolean;
  role: RoleDTO | null;
}>();

const emit = defineEmits<{
  (e: 'update:open', value: boolean): void;
  (e: 'saved'): void;
}>();

const isEdit = computed(() => props.role != null);

const submitting = ref(false);
const formRef = ref<FormInst | null>(null);

const formState = reactive<RoleCreateRequest>({
  name: '',
  code: '',
  description: '',
  status: 1,
});

const statusOptions = [
  { label: '启用', value: 1 },
  { label: '禁用', value: 0 },
];

function resetForm() {
  formState.name = '';
  formState.code = '';
  formState.description = '';
  formState.status = 1;
  formRef.value?.restoreValidation();
}

// 弹窗打开时重置 / 回填表单
watch(
  () => props.open,
  (val) => {
    if (!val) return;
    resetForm();
    if (props.role) {
      formState.name = props.role.name;
      formState.code = props.role.code;
      formState.description = props.role.description ?? '';
      formState.status = props.role.status ?? 1;
    }
  },
);

async function handleSubmit() {
  try {
    await formRef.value?.validate();
  } catch {
    return false;
  }
  submitting.value = true;
  try {
    if (props.role != null) {
      const payload: RoleUpdateRequest = {
        name: formState.name,
        code: formState.code,
        description: formState.description || undefined,
        status: formState.status,
      };
      await updateRole(props.role.id, payload);
      message.success('已更新');
    } else {
      const payload: RoleCreateRequest = {
        name: formState.name,
        code: formState.code,
        description: formState.description || undefined,
        status: formState.status,
      };
      await createRole(payload);
      message.success('已创建');
    }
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
    :title="isEdit ? '编辑角色' : '新增角色'"
    preset="dialog"
    positive-text="确定"
    negative-text="取消"
    :positive-button-props="{ loading: submitting, type: 'primary' }"
    :style="{ width: '480px' }"
    :mask-closable="false"
    @update:show="(v: boolean) => emit('update:open', v)"
    @positive-click="handleSubmit"
  >
    <n-form ref="formRef" :model="formState" label-placement="top">
      <n-form-item
        label="角色名称"
        path="name"
        :rule="{ required: true, message: '请输入角色名称' }"
      >
        <n-input v-model:value="formState.name" />
      </n-form-item>
      <n-form-item
        label="角色编码"
        path="code"
        :rule="{ required: true, message: '请输入角色编码' }"
      >
        <n-input v-model:value="formState.code" placeholder="如 super-admin" />
      </n-form-item>
      <n-form-item label="描述" path="description">
        <n-input type="textarea" v-model:value="formState.description" :rows="3" />
      </n-form-item>
      <n-form-item label="状态" path="status">
        <n-select v-model:value="formState.status" :options="statusOptions" />
      </n-form-item>
    </n-form>
  </n-modal>
</template>
