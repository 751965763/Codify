<script setup lang="ts">
/**
 * Codify 统一页面头部：标题 + 说明 + 右侧操作。
 * 全站标题统一 18px（text-lg），说明 12px；页面不再各自写标题字号。
 */
defineOptions({ name: 'PageHeader' });

withDefaults(
  defineProps<{
    description?: string;
    title: string;
  }>(),
  { description: '' },
);
</script>

<template>
  <div class="mb-4 flex flex-wrap items-start justify-between gap-3">
    <div class="min-w-0">
      <h1 class="m-0 text-lg font-semibold leading-7 tracking-tight">
        {{ title }}
      </h1>
      <p
        v-if="description"
        class="mt-0.5 text-xs text-gray-500 dark:text-gray-400"
      >
        {{ description }}
      </p>
    </div>
    <div v-if="$slots.extra" class="flex flex-wrap items-center gap-2">
      <slot name="extra" />
    </div>
  </div>
</template>