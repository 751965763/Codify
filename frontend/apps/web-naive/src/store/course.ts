import { computed, ref } from 'vue';

import { defineStore } from 'pinia';

import { courseApi, type CourseApi } from '#/api/codify/course';

/**
 * 全局课程选择（框架顶栏唯一入口）。
 *
 * 课程是作业管理、上机练习、学生分组、教学统计、案例模板、求助工单等页面的
 * 共同数据入口，因此选择器放在框架顶栏，由本 store 统一持有列表与当前选中项，
 * 各页面只读取 currentCourseId，不再各自维护下拉与请求。
 *
 * 当前课程写入 localStorage，跨页面切换与刷新后保持同一个选择。
 */
const STORAGE_KEY = 'codify:current-course-id';

export const useCourseStore = defineStore('codify-course', () => {
  const courses = ref<CourseApi.CourseDTO[]>([]);
  const loading = ref(false);
  const loaded = ref(false);
  const currentCourseId = ref<null | number>(null);
  /** 进行中的加载请求：顶栏与页面同时调用时复用同一个 Promise */
  let inflight: null | Promise<void> = null;

  const courseOptions = computed(() =>
    courses.value.map((course) => ({
      label: `${course.name}（${course.code}）`,
      value: course.id,
    })),
  );

  const currentCourse = computed(
    () =>
      courses.value.find((course) => course.id === currentCourseId.value) ?? null,
  );

  function persist() {
    if (currentCourseId.value === null) {
      localStorage.removeItem(STORAGE_KEY);
    } else {
      localStorage.setItem(STORAGE_KEY, String(currentCourseId.value));
    }
  }

  /**
   * 拉取当前用户可见课程。
   * 已加载且非强制时直接复用；加载进行中时等待同一个请求，
   * 避免顶栏与各页面重复请求同一接口，也避免页面拿到空列表。
   */
  async function loadCourses(force = false) {
    if (loaded.value && !force) return;
    if (inflight) {
      await inflight;
      return;
    }
    loading.value = true;
    inflight = (async () => {
      try {
        const list = (await courseApi.listVisibleCourses()) ?? [];
        courses.value = list;
        loaded.value = true;

        const exists = (id: null | number) =>
          id !== null && list.some((course) => course.id === id);
        // 当前选中失效（首次进入 / 课程被删 / 换了账号）时回退到本地记录或第一门课
        if (!exists(currentCourseId.value)) {
          const stored = Number(localStorage.getItem(STORAGE_KEY)) || null;
          currentCourseId.value = exists(stored) ? stored : (list[0]?.id ?? null);
          persist();
        }
      } finally {
        loading.value = false;
      }
    })();
    try {
      await inflight;
    } finally {
      inflight = null;
    }
  }

  function setCourse(id: null | number) {
    currentCourseId.value = id;
    persist();
  }

  function $reset() {
    courses.value = [];
    loading.value = false;
    loaded.value = false;
    currentCourseId.value = null;
    inflight = null;
    localStorage.removeItem(STORAGE_KEY);
  }

  return {
    $reset,
    courseOptions,
    courses,
    currentCourse,
    currentCourseId,
    loadCourses,
    loaded,
    loading,
    setCourse,
  };
});
