<script setup lang="ts">
defineOptions({ name: 'ChapterProgress' });
import type { ChapterProgressVO, GlobalProgressVO } from '#/api/system/chapter';

defineProps<{
  global?: GlobalProgressVO | null;
  chapters?: ChapterProgressVO[];
}>();

/** 章节时间线节点状态类型（驱动节点圆圈颜色）。 */
type TimelineType = 'default' | 'success' | 'warning';

/**
 * 章节节点状态类型：
 * - 未解锁 → default（灰）
 * - 已解锁但未完成 → warning（黄/橙）
 * - 已解锁且已完成 → success（绿）
 */
function chapterType(ch: ChapterProgressVO): TimelineType {
  if (!ch.isUnlocked) return 'default';
  if (ch.totalCards > 0 && ch.doneCards >= ch.totalCards) return 'success';
  return 'warning';
}

/** 章节节点状态文字。 */
function chapterStatusText(ch: ChapterProgressVO): string {
  if (!ch.isUnlocked) return '未解锁';
  if (ch.totalCards > 0 && ch.doneCards >= ch.totalCards) return '已完成';
  return '学习中';
}

/**
 * 全局节点状态类型（同章节逻辑，依据卡片完成度）。
 */
function globalType(g: GlobalProgressVO): TimelineType {
  if (g.totalCards === 0) return 'default';
  if (g.doneCards >= g.totalCards) return 'success';
  return 'warning';
}

/** 全局节点状态文字。 */
function globalStatusText(g: GlobalProgressVO): string {
  if (g.totalCards === 0) return '暂无卡片';
  if (g.doneCards >= g.totalCards) return '已完成';
  return '学习中';
}
</script>

<template>
  <div class="chapter-progress">
    <!-- 全局进度：保留摘要文字，并用单节点水平时间线替代原 n-progress 进度条 -->
    <div v-if="global" class="mb-4">
      <div class="mb-2 flex items-center justify-between text-sm">
        <span class="font-medium">总进度</span>
        <span class="text-gray-500">
          {{ global.doneCards }}/{{ global.totalCards }} 张 ·
          已解锁章节 {{ global.unlockedChapters }}/{{ global.totalChapters }}
        </span>
      </div>
      <n-timeline horizontal>
        <n-timeline-item
          :type="globalType(global)"
          :title="`${global.doneCards}/${global.totalCards} 张`"
          :content="globalStatusText(global)"
          :time="`已解锁章节 ${global.unlockedChapters}/${global.totalChapters}`"
        />
      </n-timeline>
    </div>

    <!-- 章节维度进度：改为水平时间线，节点颜色区分解锁/完成状态 -->
    <div v-if="chapters && chapters.length" class="chapters-timeline">
      <n-timeline horizontal>
        <n-timeline-item
          v-for="ch in chapters"
          :key="ch.chapterId"
          :type="chapterType(ch)"
          :title="ch.chapterName"
          :content="chapterStatusText(ch)"
          :time="`${ch.doneCards}/${ch.totalCards} 张`"
        />
      </n-timeline>
    </div>

    <n-empty
      v-if="(!chapters || !chapters.length) && !global"
      description="暂无进度数据"
      size="small"
    />
  </div>
</template>

<style scoped>
.chapter-progress {
  width: 100%;
}

/* 章节较多时允许横向滚动，避免节点被压缩 */
.chapters-timeline {
  overflow-x: auto;
  padding-bottom: 4px;
}

.chapters-timeline :deep(.n-timeline-item) {
  min-width: 150px;
}
</style>
