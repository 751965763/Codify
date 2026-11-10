<script setup lang="ts">
import type { VbenFormSchema } from '#/adapter/form';

import type { Recordable } from '@vben/types';

import { computed, ref } from 'vue';

import { ProfilePasswordSetting, z } from '@vben/common-ui';

import { useMessage } from 'naive-ui';

import { changePasswordApi } from '#/api/core/user';

const message = useMessage();
const submitting = ref(false);
const passwordRef = ref<InstanceType<typeof ProfilePasswordSetting>>();

const formSchema = computed((): VbenFormSchema[] => {
  return [
    {
      fieldName: 'oldPassword',
      label: '旧密码',
      component: 'VbenInputPassword',
      componentProps: {
        placeholder: '请输入旧密码',
      },
      rules: z.string({ error: '请输入旧密码' }).min(1, { message: '请输入旧密码' }),
    },
    {
      fieldName: 'newPassword',
      label: '新密码',
      component: 'VbenInputPassword',
      componentProps: {
        passwordStrength: true,
        placeholder: '请输入新密码',
      },
      rules: z.string({ error: '请输入新密码' }).min(6, { message: '新密码长度至少 6 位' }),
    },
    {
      fieldName: 'confirmPassword',
      label: '确认密码',
      component: 'VbenInputPassword',
      componentProps: {
        passwordStrength: true,
        placeholder: '请再次输入新密码',
      },
      dependencies: {
        rules(values) {
          const { newPassword } = values;
          return z
            .string({ error: '请再次输入新密码' })
            .min(1, { message: '请再次输入新密码' })
            .refine((value) => value === newPassword, {
              message: '两次输入的密码不一致',
            });
        },
        triggerFields: ['newPassword'],
      },
    },
  ];
});

async function handleSubmit(values: Recordable<any>) {
  if (submitting.value) {
    return;
  }
  submitting.value = true;
  try {
    await changePasswordApi({
      oldPassword: values?.oldPassword ?? '',
      newPassword: values?.newPassword ?? '',
    });
    message.success('密码修改成功');
    // 清空表单，避免旧密码残留在输入框中
    try {
      await passwordRef.value?.getFormApi().resetForm();
    } catch {
      // 表单重置失败不影响主流程
    }
  } catch {
    // 错误提示由 request 拦截器统一处理（如「旧密码不正确」）
  } finally {
    submitting.value = false;
  }
}
</script>
<template>
  <ProfilePasswordSetting
    ref="passwordRef"
    class="w-1/3"
    :form-schema="formSchema"
    @submit="handleSubmit"
  />
</template>
