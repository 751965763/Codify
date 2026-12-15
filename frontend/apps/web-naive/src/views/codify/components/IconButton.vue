<script setup lang="ts">
/**
 * 列表操作图标按钮：图标 + hover 文字提示（tooltip），与考试管理等页面风格统一。
 * 也可作为 <NPopconfirm> 的 trigger 使用；带 href 时渲染为外链按钮。
 */
import type { Component } from 'vue';

import { NButton, NIcon, NTooltip } from 'naive-ui';

defineOptions({ name: 'IconButton' });

const props = withDefaults(
  defineProps<{
    icon: Component;
    tooltip: string;
    type?: 'default' | 'error' | 'info' | 'primary' | 'success' | 'warning';
    size?: 'large' | 'medium' | 'small' | 'tiny';
    disabled?: boolean;
    loading?: boolean;
    href?: string;
  }>(),
  { type: 'default', size: 'small' },
);

const emit = defineEmits<{ click: [event: MouseEvent] }>();
</script>

<template>
  <NTooltip trigger="hover">
    <template #trigger>
      <NButton
        circle
        quaternary
        :size="props.size"
        :type="props.type"
        :disabled="props.disabled"
        :loading="props.loading"
        :tag="props.href ? 'a' : undefined"
        :href="props.href"
        :target="props.href ? '_blank' : undefined"
        @click="emit('click', $event)"
      >
        <NIcon :size="props.size === 'tiny' ? 14 : 15">
          <component :is="props.icon" />
        </NIcon>
      </NButton>
    </template>
    {{ props.tooltip }}
  </NTooltip>
</template>
