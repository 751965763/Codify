<script lang="ts" setup>
import type { VbenFormSchema } from '@vben/common-ui';

import { computed, markRaw } from 'vue';

import { AuthenticationLogin, SliderCaptcha, z } from '@vben/common-ui';
import { $t } from '@vben/locales';
import { usePreferences } from '@vben/preferences';

import CodeEditorAnimation from '#/layouts/code-editor-animation.vue';
import { useAuthStore } from '#/store';

defineOptions({ name: 'Login' });

const authStore = useAuthStore();
// 居中布局下左品牌区不渲染，编辑器动画改在表单卡片顶部展示；
// 左/右分栏布局下品牌区已有动画，此处不再重复。
const { authPanelCenter } = usePreferences();

const formSchema = computed((): VbenFormSchema[] => {
  return [
    {
      component: 'VbenInput',
      componentProps: {
        autocomplete: 'username',
        placeholder: $t('authentication.usernameTip'),
      },
      fieldName: 'username',
      label: $t('authentication.username'),
      rules: z.string().min(1, { message: $t('authentication.usernameTip') }),
    },
    {
      component: 'VbenInputPassword',
      componentProps: {
        autocomplete: 'current-password',
        placeholder: $t('authentication.password'),
      },
      fieldName: 'password',
      label: $t('authentication.password'),
      rules: z.string().min(1, { message: $t('authentication.passwordTip') }),
    },
    {
      component: markRaw(SliderCaptcha),
      fieldName: 'captcha',
      rules: z.boolean().refine((value) => value, {
        message: $t('authentication.verifyRequiredTip'),
      }),
    },
  ];
});
</script>

<template>
  <div class="codify-login-form">
    <AuthenticationLogin
      :form-schema="formSchema"
      :loading="authStore.loginLoading"
      :show-code-login="false"
      :show-forget-password="false"
      :show-qrcode-login="false"
      :show-register="false"
      :show-third-party-login="false"
      submit-button-text="登录 Codify"
      @submit="authStore.authLogin"
    >
      <template #title>
        <CodeEditorAnimation v-if="authPanelCenter" class="codify-login-editor" />
        <h1 class="codify-login-heading">欢迎回到 Codify</h1>
        <p class="codify-login-subtitle">
          登录后选择课程，开始编程学习、上机实训与版本管理。
        </p>
      </template>
      <template #third-party-login></template>
      <template #to-register></template>
    </AuthenticationLogin>
  </div>
</template>

<style scoped>
/* 居中布局下：编辑器动画位于表单顶部，与标题保持呼吸感 */
.codify-login-editor {
  display: block;
  margin-bottom: 22px;
}
</style>
