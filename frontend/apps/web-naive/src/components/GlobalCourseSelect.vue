<script setup lang="ts">
import { onMounted } from 'vue';

import { NSelect } from 'naive-ui';

import { useCourseStore } from '#/store/course';

defineOptions({ name: 'GlobalCourseSelect' });

/**
 * 框架顶栏的全局课程选择器。
 *
 * 课程是作业管理、上机练习、学生分组、教学统计、案例模板、求助工单等页面的
 * 共同数据入口，放在顶栏后各页面不再重复放置下拉，切换课程全局生效。
 */
const courseStore = useCourseStore();

onMounted(() => {
  void courseStore.loadCourses();
});
</script>

<template>
  <div class="mr-2 flex items-center gap-2">
    <span class="hidden whitespace-nowrap text-sm text-muted-foreground sm:inline">
      课程
    </span>
    <NSelect
      :value="courseStore.currentCourseId"
      :options="courseStore.courseOptions"
      :loading="courseStore.loading"
      :disabled="courseStore.loading || courseStore.courseOptions.length === 0"
      placeholder="请选择课程"
      filterable
      size="small"
      class="!w-52 sm:!w-64"
      @update:value="courseStore.setCourse($event)"
    />
  </div>
</template>
