<script setup lang="ts">
defineOptions({ name: 'AssignmentManagePage' });

import { computed, onMounted, ref } from 'vue';

import { NButton, NSelect, useMessage } from 'naive-ui';

import { courseApi, type CourseApi } from '#/api/codify/course';
import AssignmentManage from '#/views/codify/course/manage/components/AssignmentManage.vue';

const message = useMessage();
const loading = ref(false);
const courses = ref<CourseApi.CourseDTO[]>([]);
const selectedCourseId = ref<null | number>(null);
const courseOptions = computed(() =>
  courses.value.map((course) => ({
    label: `${course.name}（${course.code}）`,
    value: course.id,
  })),
);

async function loadCourses() {
  loading.value = true;
  try {
    courses.value = (await courseApi.listVisibleCourses()) ?? [];
    if (
      selectedCourseId.value === null ||
      !courses.value.some((course) => course.id === selectedCourseId.value)
    ) {
      selectedCourseId.value = courses.value[0]?.id ?? null;
    }
  } catch {
    message.error('课程加载失败，请刷新重试');
  } finally {
    loading.value = false;
  }
}

onMounted(loadCourses);
</script>

<template>
  <div class="p-4">
    <!-- 课程选择条：课程是本页全部数据的入口，固定在页面最顶端 -->
    <div
      class="mb-3 flex flex-wrap items-center gap-2 rounded-lg border border-gray-200 bg-gray-50/60 px-3 py-2 dark:border-gray-700 dark:bg-gray-800/40"
    >
      <span class="whitespace-nowrap text-sm text-gray-500">课程</span>
      <NSelect
        :value="selectedCourseId"
        :options="courseOptions"
        :loading="loading"
        :disabled="loading || courseOptions.length === 0"
        placeholder="请选择课程"
        filterable
        class="w-64"
        @update:value="selectedCourseId = $event"
      />
      <NButton :loading="loading" @click="loadCourses">刷新</NButton>
    </div>

    <div class="mb-4">
      <h1 class="text-lg font-medium">作业管理</h1>
      <p class="mt-1 text-sm text-gray-500">
        按课程发布作业，查看学生提交、登记成绩并对比多次提交版本。
      </p>
    </div>

    <div
      v-if="!loading && courseOptions.length === 0"
      class="rounded-lg border border-dashed border-gray-300 px-4 py-12 text-center text-sm text-gray-400 dark:border-gray-700"
    >
      暂无可管理课程，请先在课程管理中创建课程或确认任课关系。
    </div>
    <div
      v-else-if="!loading && selectedCourseId === null"
      class="rounded-lg border border-dashed border-gray-300 px-4 py-12 text-center text-sm text-gray-400 dark:border-gray-700"
    >
      请选择课程后管理作业。
    </div>
    <div
      v-else-if="selectedCourseId !== null"
      class="rounded-lg border border-gray-200 p-4 dark:border-gray-700"
    >
      <AssignmentManage :key="selectedCourseId" :course-id="selectedCourseId" />
    </div>
  </div>
</template>
