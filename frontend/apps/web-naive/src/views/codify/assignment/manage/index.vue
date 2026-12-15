<script setup lang="ts">
defineOptions({ name: 'AssignmentManagePage' });

import { onMounted } from 'vue';

import AssignmentManage from '#/views/codify/course/manage/components/AssignmentManage.vue';
import { useCourseStore } from '#/store';

// 课程由框架顶栏的全局选择器提供，本页不再维护下拉与请求
const courseStore = useCourseStore();

onMounted(() => {
  void courseStore.loadCourses();
});
</script>

<template>
  <div class="p-4">
    <div
      v-if="courseStore.loaded && courseStore.courseOptions.length === 0"
      class="rounded-lg border border-dashed border-gray-300 px-4 py-12 text-center text-sm text-gray-400 dark:border-gray-700"
    >
      暂无可管理课程，请先在课程管理中创建课程或确认任课关系。
    </div>
    <div
      v-else-if="courseStore.loaded && courseStore.currentCourseId === null"
      class="rounded-lg border border-dashed border-gray-300 px-4 py-12 text-center text-sm text-gray-400 dark:border-gray-700"
    >
      请在顶部选择课程后管理作业。
    </div>
    <div
      v-else-if="courseStore.currentCourseId !== null"
      class="rounded-lg border border-gray-200 p-4 dark:border-gray-700"
    >
      <AssignmentManage
        :key="courseStore.currentCourseId"
        :course-id="courseStore.currentCourseId"
      />
    </div>
  </div>
</template>
