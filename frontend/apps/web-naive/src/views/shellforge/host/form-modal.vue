<script setup lang="ts">
defineOptions({ name: 'HostFormModal' });
import { computed, reactive, ref, watch } from 'vue';
// naive-ui 组件统一由 vite.config.ts 中的 NaiveUiResolver 在模板 <n-xxx> 处自动解析
import { useMessage } from 'naive-ui';
import {
  hostApi,
  type AuthType,
  type HostCreateRequest,
  type HostDTO,
  type HostUpdateRequest,
} from '#/api/shellforge/host';
import {
  hostGroupApi,
  type HostGroupDTO,
} from '#/api/shellforge/host-group';

const message = useMessage();

const props = defineProps<{
  open: boolean;
  host: HostDTO | null;
}>();

const emit = defineEmits<{
  (e: 'update:open', value: boolean): void;
  (e: 'saved'): void;
}>();

const submitting = ref(false);
const ipReg =
  /^((25[0-5]|2[0-4]\d|1\d\d|[1-9]?\d)\.){3}(25[0-5]|2[0-4]\d|1\d\d|[1-9]?\d)$/;

const formRef = ref<any>();
const formState = reactive({
  name: '',
  ip: '',
  port: 22 as number | null,
  username: '',
  authType: 'PASSWORD' as AuthType,
  password: '',
  privateKey: '',
  passphrase: '',
  enabled: true,
  groupId: null as number | null,
});

// Host group tree for group selection
const groupTree = ref<HostGroupDTO[]>([]);
const groupTreeLoaded = ref(false);

function toGroupTreeNodes(list: HostGroupDTO[]): any[] {
  return (list ?? []).map((g) => ({
    value: g.id,
    label: g.name,
    key: g.id,
    children: toGroupTreeNodes(g.children ?? []),
  }));
}

async function ensureGroupsLoaded() {
  if (groupTreeLoaded.value) return;
  try {
    const tree = await hostGroupApi.hostGroupTree();
    groupTree.value = tree ?? [];
    groupTreeLoaded.value = true;
  } catch {
    // interceptor handles
  }
}

const isEdit = computed(() => props.host != null);

watch(
  () => props.open,
  (val) => {
    if (!val) return;
    resetForm();
    if (props.host) {
      formState.name = props.host.name ?? '';
      formState.ip = props.host.ip;
      formState.port = props.host.port;
      formState.username = props.host.username;
      formState.authType = props.host.authType;
      formState.enabled = props.host.enabled;
      formState.groupId = props.host.groupId ?? null;
    }
    ensureGroupsLoaded();
  },
);

function resetForm() {
  formState.name = '';
  formState.ip = '';
  formState.port = 22;
  formState.username = '';
  formState.authType = 'PASSWORD';
  formState.password = '';
  formState.privateKey = '';
  formState.passphrase = '';
  formState.enabled = true;
  formState.groupId = null;
}

const rules = {
  ip: {
    required: true,
    message: '请输入 IP',
    trigger: 'blur',
    validator: (_rule: any, value: string) => {
      if (!value) return new Error('请输入 IP');
      if (!ipReg.test(value)) return new Error('IP 格式不合法');
      return true;
    },
  },
  port: {
    required: true,
    type: 'number',
    message: '请输入端口',
    trigger: ['blur', 'change'],
    validator: (_rule: any, value: number | null) => {
      if (value === null || value === undefined || Number.isNaN(value)) {
        return new Error('请输入端口');
      }
      return true;
    },
  },
  username: { required: true, message: '请输入用户名', trigger: 'blur' },
  password: {
    validator: (_rule: any, value: string) => {
      if (formState.authType === 'PASSWORD' && !value) {
        return new Error('密码认证方式下必须填写密码');
      }
      return true;
    },
    trigger: 'blur',
  },
  privateKey: {
    validator: (_rule: any, value: string) => {
      if (formState.authType === 'KEY' && !value) {
        return new Error('密钥认证方式下必须填写私钥');
      }
      return true;
    },
    trigger: 'blur',
  },
};

async function handleOk() {
  try {
    await formRef.value?.validate();
  } catch {
    return false;
  }
  submitting.value = true;
  try {
    const base = {
      name: formState.name || undefined,
      ip: formState.ip,
      port: formState.port ?? 22,
      username: formState.username,
      authType: formState.authType,
      enabled: formState.enabled,
      groupId: formState.groupId ?? null,
    };
    if (isEdit.value && props.host) {
      const payload: HostUpdateRequest = {
        ...base,
        password: formState.password || undefined,
        privateKey: formState.privateKey || undefined,
        passphrase: formState.passphrase || undefined,
      };
      await hostApi.updateHost(props.host.id, payload);
      message.success('已更新');
    } else {
      const payload: HostCreateRequest = {
        ...base,
        password:
          formState.authType === 'PASSWORD' ? formState.password : undefined,
        privateKey: formState.authType === 'KEY' ? formState.privateKey : undefined,
        passphrase: formState.passphrase || undefined,
      };
      await hostApi.createHost(payload);
      message.success('已创建');
    }
    emit('update:open', false);
    emit('saved');
    return false; // 手动控制关闭，阻止 naive-ui preset="dialog" 自动关闭
  } catch {
    // interceptor handles
    return false;
  } finally {
    submitting.value = false;
  }
}

function handleCancel() {
  emit('update:open', false);
}
</script>

<template>
  <n-modal
    :show="open"
    :title="isEdit ? '编辑主机' : '新增主机'"
    preset="dialog"
    positive-text="确定"
    negative-text="取消"
    :positive-button-props="{ loading: submitting, type: 'primary' }"
    :style="{ width: '560px' }"

    :closable="true"
    :mask-closable="false"
    @positive-click="handleOk"
    @negative-click="handleCancel"
    @update:show="(v: boolean) => emit('update:open', v)"
  >
    <n-form ref="formRef" :model="formState" :rules="rules" label-placement="top">
      <n-form-item label="名称" path="name">
        <n-input v-model:value="formState.name" placeholder="可选，便于识别" />
      </n-form-item>
      <n-form-item label="IP 地址" path="ip">
        <n-input v-model:value="formState.ip" placeholder="例如 192.168.1.10" />
      </n-form-item>
      <n-form-item label="所属分组" path="groupId">
        <n-tree-select
          v-model:value="formState.groupId"
          :options="toGroupTreeNodes(groupTree)"
          :default-expand-all="true"
          placeholder="可选，未分组"
          clearable
          filterable
        />
      </n-form-item>
      <n-form-item label="端口" path="port">
        <n-input-number v-model:value="formState.port" :min="1" :max="65535" style="width: 100%" />
      </n-form-item>
      <n-form-item label="用户名" path="username">
        <n-input v-model:value="formState.username" placeholder="登录用户名" />
      </n-form-item>
      <n-form-item label="认证方式" path="authType">
        <n-radio-group v-model:value="formState.authType">
          <n-radio value="PASSWORD">密码</n-radio>
          <n-radio value="KEY">私钥</n-radio>
        </n-radio-group>
      </n-form-item>
      <n-form-item v-if="formState.authType === 'PASSWORD'" label="密码" path="password">
        <n-input v-model:value="formState.password" type="password" placeholder="主机登录密码" />
      </n-form-item>
      <n-form-item v-if="formState.authType === 'KEY'" label="私钥" path="privateKey">
        <n-input
          v-model:value="formState.privateKey"
          type="textarea"
          :rows="4"
          placeholder="粘贴私钥内容 (BEGIN ... PRIVATE KEY)"
        />
      </n-form-item>
      <n-form-item v-if="formState.authType === 'KEY'" label="私钥口令" path="passphrase">
        <n-input v-model:value="formState.passphrase" type="password" placeholder="可选" />
      </n-form-item>
      <n-form-item path="enabled">
        <n-checkbox :checked="formState.enabled" @update:checked="(v: boolean) => (formState.enabled = v)">启用</n-checkbox>
      </n-form-item>
    </n-form>
  </n-modal>
</template>
