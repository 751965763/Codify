<script setup lang="ts">
/**
 * ${esc.lineComment(names.menuName)} 新增 / 编辑表单弹窗（由 Codify 代码生成器生成）。
 *
 * 通信约定：
 * - props.open          控制弹窗显隐
 * - props.${names.camelName}   null = 新增；非 null = 编辑（回填）
 * - emit('update:open', false)  关闭弹窗
 * - emit('saved')               保存成功后通知父组件刷新列表
 */
defineOptions({ name: '${names.pascalName}FormModal' });
import { computed, reactive, ref, watch } from 'vue';
import type { FormInst } from 'naive-ui';
import { useMessage } from 'naive-ui';
import { create${names.camelName?cap_first}, update${names.camelName?cap_first} } from '#/api/system/${names.kebabName}';
import type {
  ${names.pascalName}CreateRequest,
  ${names.pascalName}DTO,
  ${names.pascalName}UpdateRequest,
} from '#/api/system/${names.kebabName}';

<#function initialValue(col)>
  <#if col.javaName == 'status'><#return "1">
  <#elseif col.javaType == 'Boolean'><#return "false">
  <#elseif col.javaType == 'String'><#return "''">
  <#else><#return "undefined">
  </#if>
</#function>

<#assign hasStatus = false>
<#list cols as col><#if col.javaName == 'status'><#assign hasStatus = true></#if></#list>

const message = useMessage();

const props = defineProps<{
  open: boolean;
  ${names.camelName}: ${names.pascalName}DTO | null;
}>();

const emit = defineEmits<{
  (e: 'update:open', value: boolean): void;
  (e: 'saved'): void;
}>();

const isEdit = computed(() => props.${names.camelName} != null);

const submitting = ref(false);
const formRef = ref<FormInst | null>(null);

const formState = reactive<${names.pascalName}CreateRequest>({
<#list cols as col>  ${col.javaName}: <#if col.javaName == 'status'>1<#elseif col.javaType == 'Boolean'>false<#elseif col.javaType == 'String'>''<#else>undefined</#if>,
</#list>});

<#if hasStatus>
const statusOptions = [
  { label: '启用', value: 1 },
  { label: '禁用', value: 0 },
];
</#if>

function resetForm() {
<#list cols as col>  formState.${col.javaName} = <#if col.javaName == 'status'>1<#elseif col.javaType == 'Boolean'>false<#elseif col.javaType == 'String'>''<#else>undefined</#if>;
</#list>  formRef.value?.restoreValidation();
}

// 弹窗打开时重置 / 回填表单
watch(
  () => props.open,
  (val) => {
    if (!val) return;
    resetForm();
    if (props.${names.camelName}) {
<#list cols as col>      formState.${col.javaName} = props.${names.camelName}?.${col.javaName} ?? <#if col.javaName == 'status'>1<#elseif col.javaType == 'Boolean'>false<#elseif col.javaType == 'String'>''<#else>undefined</#if>;
</#list>    }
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
    if (props.${names.camelName} != null) {
      const payload: ${names.pascalName}UpdateRequest = {
<#list cols as col>        ${col.javaName}: formState.${col.javaName}<#if col.javaType == 'String'> || undefined</#if>,
</#list>      };
      await update${names.camelName?cap_first}(props.${names.camelName}.${pk.javaName}, payload);
      message.success('已更新');
    } else {
      const payload: ${names.pascalName}CreateRequest = {
<#list cols as col>        ${col.javaName}: formState.${col.javaName}<#if col.javaType == 'String'> || undefined</#if>,
</#list>      };
      await create${names.camelName?cap_first}(payload);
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
    :title="isEdit ? '编辑${esc.jsString(names.menuName)}' : '新增${esc.jsString(names.menuName)}'"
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
<#list cols as col>      <n-form-item
        label="${esc.htmlText(col.comment!col.javaName)}"
        path="${col.javaName}"
<#if col.javaName != 'status' && col.javaType == 'String' && !col.nullable>        :rule="{ required: true, message: '请输入${esc.jsString(col.comment!col.javaName)}' }"
</#if>      >
<#if col.javaName == 'status'>        <n-select v-model:value="formState.status" :options="statusOptions" />
<#elseif col.javaType == 'Boolean'>        <n-switch v-model:value="formState.${col.javaName}" />
<#elseif (col.javaType == 'Long' || col.javaType == 'Integer' || col.javaType == 'BigDecimal')>        <n-input-number v-model:value="formState.${col.javaName}" style="width: 100%" />
<#else>        <n-input v-model:value="formState.${col.javaName}" />
</#if>      </n-form-item>
</#list>    </n-form>
  </n-modal>
</template>
