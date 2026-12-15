<script setup lang="ts">
/**
 * Markdown 只读渲染（学生端作业说明、卡片预览等）。
 *
 * <p>内容经 {@link renderMarkdown} 白名单净化后插入，图片自适应容器宽度。</p>
 */
import { computed } from 'vue';

import { renderMarkdown } from '#/utils/markdown';

const props = withDefaults(
  defineProps<{
    /** 限制最大高度并裁切（列表卡片用） */
    clamp?: boolean;
    content?: null | string;
    emptyText?: string;
  }>(),
  {
    clamp: false,
    content: '',
    emptyText: '暂无内容',
  },
);

const html = computed(() => renderMarkdown(props.content));
</script>

<template>
  <!-- eslint-disable-next-line vue/no-v-html -->
  <div v-if="html" class="md-body" :class="{ 'md-body--clamp': clamp }" v-html="html"></div>
  <div v-else class="text-xs text-gray-400">{{ emptyText }}</div>
</template>
