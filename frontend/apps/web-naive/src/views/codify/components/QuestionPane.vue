<script setup lang="ts">
defineOptions({ name: 'QuestionPane' });
import { computed } from 'vue';
import { marked } from 'marked';

const props = defineProps<{
  title: string;
  currentPage: number;
}>();

const emit = defineEmits<{
  (e: 'pageChange', page: number): void;
}>();

/** 按 <!--page--> 分割题目内容 */
const pages = computed<string[]>(() => {
  if (!props.title) {
    return [''];
  }
  const parts = props.title.split('<!--page-->');
  // 过滤掉空白页
  return parts.length > 0 ? parts : [props.title];
});

const totalPages = computed(() => pages.value.length);

const pageDisplay = computed(() => `第 ${props.currentPage} / ${totalPages.value} 步`);

/** 当前页渲染的 HTML */
const renderedHtml = computed(() => {
  const raw = pages.value[props.currentPage - 1] || '';
  if (!raw.trim()) {
    return '<p class="text-gray-400 italic">（本页无内容）</p>';
  }
  try {
    return marked.parse(raw) as string;
  } catch {
    return raw;
  }
});

function goTo(page: number) {
  if (page >= 1 && page <= totalPages.value) {
    emit('pageChange', page);
  }
}

function goNext() {
  goTo(props.currentPage + 1);
}

function goPrev() {
  goTo(props.currentPage - 1);
}
</script>

<template>
  <div class="question-pane flex h-full flex-col">
    <!-- 进度指示器 -->
    <div class="flex items-center justify-between border-b border-gray-200 px-3 py-2">
      <span class="text-sm font-medium text-gray-600">
        {{ totalPages > 1 ? pageDisplay : '题目要求' }}
      </span>
      <div v-if="totalPages > 1" class="flex items-center gap-1">
        <n-button
          size="small"
          :disabled="currentPage <= 1"
          @click="goPrev"
        >
          <template #icon><n-icon><ChevronLeftIcon /></n-icon></template>
          上一步
        </n-button>
        <span class="min-w-[80px] text-center text-sm text-gray-500">{{ pageDisplay }}</span>
        <n-button
          size="small"
          :disabled="currentPage >= totalPages"
          @click="goNext"
        >
          下一步
          <template #icon><n-icon><ChevronRightIcon /></n-icon></template>
        </n-button>
      </div>
    </div>

    <!-- 题目内容区域 -->
    <div class="flex-1 overflow-auto p-4">
      <div
        class="prose prose-sm max-w-none"
        v-html="renderedHtml"
      />
    </div>

    <!-- 底部分页（多页时显示） -->
    <div
      v-if="totalPages > 1"
      class="flex items-center justify-center gap-2 border-t border-gray-200 px-3 py-2"
    >
      <n-pagination
        :page="currentPage"
        :item-count="totalPages"
        :page-size="1"
        size="small"
        :show-quick-jump="true"
        @update:page="goTo"
      />
    </div>
  </div>
</template>

<style scoped>
.question-pane :deep(.prose) {
  font-size: 14px;
  line-height: 1.7;
}
.question-pane :deep(.prose code) {
  background: #f0f0f0;
  padding: 2px 6px;
  border-radius: 3px;
  font-size: 13px;
}
.question-pane :deep(.prose pre) {
  background: #1e1e1e;
  color: #d4d4d4;
  padding: 12px;
  border-radius: 6px;
  overflow-x: auto;
}
.question-pane :deep(.prose pre code) {
  background: transparent;
  color: inherit;
  padding: 0;
}
</style>
