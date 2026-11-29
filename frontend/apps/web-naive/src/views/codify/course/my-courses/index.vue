<script setup lang="ts">
defineOptions({ name: 'MyCourses' });

import { computed, onMounted, reactive, ref } from 'vue';
import { useRouter } from 'vue-router';

import { useUserStore } from '@vben/stores';
import {
  NButton,
  NEmpty,
  NForm,
  NFormItem,
  NInput,
  NModal,
  NSpin,
  NTag,
  useMessage,
} from 'naive-ui';

import { courseApi, type CourseApi } from '#/api/codify/course';

type CourseTab = 'learning' | 'teaching';

const router = useRouter();
const message = useMessage();
const userStore = useUserStore();

const loading = ref(false);
const creating = ref(false);
const showCreate = ref(false);
const keyword = ref('');
const courses = ref<CourseApi.CourseDTO[]>([]);
const activeTab = ref<CourseTab>('teaching');

const createForm = reactive({
  code: '',
  description: '',
  name: '',
  term: '',
});

const roles = computed(() => userStore.userInfo?.roles ?? []);
const isAdmin = computed(() => roles.value.includes('super-admin'));
const canTeach = computed(
  () => isAdmin.value || roles.value.includes('teacher'),
);
const canLearn = computed(
  () => isAdmin.value || roles.value.includes('student'),
);

const tabCounts = computed(() => ({
  learning: courses.value.filter((course) => course.learning !== false).length,
  teaching: courses.value.filter((course) => course.teaching !== false).length,
}));

const visibleCourses = computed(() => {
  const query = keyword.value.trim().toLocaleLowerCase();
  return courses.value
    .filter((course) => {
      const inTab =
        activeTab.value === 'teaching'
          ? course.teaching !== false
          : course.learning !== false;
      if (!inTab) {
        return false;
      }
      if (!query) {
        return true;
      }
      return [course.name, course.code, course.description, course.term]
        .filter(Boolean)
        .some((value) => String(value).toLocaleLowerCase().includes(query));
    })
    .sort((a, b) => a.id - b.id);
});

const firstCourseId = computed(() =>
  courses.value.length ? Math.min(...courses.value.map((course) => course.id)) : 0,
);

const covers = [
  '/images/course-cover-linux.webp',
  '/images/course-cover-humanities.webp',
  '/images/course-cover-web.webp',
];

function coverFor(course: CourseApi.CourseDTO) {
  const name = course.name.toLocaleLowerCase();
  if (/linux|云计算|服务器|操作系统/.test(name)) {
    return covers[0];
  }
  if (/儒|复兴|启蒙|人文|历史|哲学|文化/.test(name)) {
    return covers[1];
  }
  if (/网页|前端|web|项目|实训|编程/.test(name)) {
    return covers[2];
  }
  return covers[Math.abs(course.id) % covers.length] ?? covers[0];
}

function teacherLabel(course: CourseApi.CourseDTO) {
  if (course.teaching && course.learning) {
    return '教 / 学';
  }
  return activeTab.value === 'teaching' ? '教' : '学';
}

async function loadCourses() {
  loading.value = true;
  try {
    courses.value = (await courseApi.listVisibleCourses()) ?? [];
  } catch {
    // 请求拦截器统一提示
  } finally {
    loading.value = false;
  }
}

function enterWorkspace(course: CourseApi.CourseDTO) {
  const href = router.resolve({
    name: 'WorkspacePage',
    params: { workspaceId: 0 },
    query: { courseId: String(course.id), fullscreen: '1' },
  }).href;
  const tab = window.open(new URL(href, window.location.href).href, '_blank');
  if (!tab) {
    void router.push(href);
    return;
  }
  message.success(`已在新标签页打开「${course.name}」的 Coding 工作台`);
}

function openCreate() {
  Object.assign(createForm, {
    code: '',
    description: '',
    name: '',
    term: '',
  });
  showCreate.value = true;
}

async function createCourse() {
  if (!createForm.name.trim() || !createForm.code.trim()) {
    message.warning('请填写课程名称和课程编号');
    return;
  }
  creating.value = true;
  try {
    await courseApi.create({
      code: createForm.code.trim(),
      description: createForm.description.trim() || undefined,
      name: createForm.name.trim(),
      term: createForm.term.trim() || undefined,
      templateType: 'VUE',
    });
    showCreate.value = false;
    activeTab.value = 'teaching';
    await loadCourses();
    message.success('课程创建成功');
  } finally {
    creating.value = false;
  }
}

onMounted(async () => {
  if (!canTeach.value && canLearn.value) {
    activeTab.value = 'learning';
  }
  await loadCourses();
});
</script>

<template>
  <div class="codify-course-page">
    <div class="codify-course-shell">
      <div class="codify-course-tabs" role="tablist" aria-label="课程类型">
        <button
          class="codify-course-tab"
          :class="{ 'codify-course-tab--active': activeTab === 'teaching' }"
          role="tab"
          :aria-selected="activeTab === 'teaching'"
          @click="activeTab = 'teaching'"
        >
          我教的课{{ tabCounts.teaching ? ` · ${tabCounts.teaching}` : '' }}
        </button>
        <button
          class="codify-course-tab"
          :class="{ 'codify-course-tab--active': activeTab === 'learning' }"
          role="tab"
          :aria-selected="activeTab === 'learning'"
          @click="activeTab = 'learning'"
        >
          我学的课{{ tabCounts.learning ? ` · ${tabCounts.learning}` : '' }}
        </button>
      </div>

      <div class="codify-course-toolbar">
        <div class="codify-course-actions">
          <NButton
            v-if="canTeach"
            type="primary"
            @click="openCreate"
          >
            <template #icon>
              <span aria-hidden="true">＋</span>
            </template>
            新建课程
          </NButton>
        </div>
        <NInput
          v-model:value="keyword"
          class="codify-search"
          clearable
          placeholder="搜索课程名称、编号或学期"
        >
          <template #prefix>
            <svg
              width="16"
              height="16"
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              stroke-width="2"
              stroke-linecap="round"
              aria-hidden="true"
            >
              <circle cx="11" cy="11" r="7" />
              <path d="m20 20-3.5-3.5" />
            </svg>
          </template>
        </NInput>
      </div>

      <NSpin :show="loading">
        <NEmpty
          v-if="visibleCourses.length === 0 && !loading"
          class="py-20"
          :description="
            keyword
              ? '没有找到匹配的课程'
              : activeTab === 'teaching'
                ? '暂无任教课程，点击上方新建课程开始教学'
                : '暂无已选课程，请联系任课教师加入课程'
          "
        />

        <div v-else class="codify-course-grid">
          <article
            v-for="course in visibleCourses"
            :key="course.id"
            class="codify-course-card"
          >
            <div class="codify-course-cover">
              <img
                :src="coverFor(course)"
                :alt="`${course.name}课程封面`"
                loading="lazy"
              />
              <span class="codify-course-badge">
                {{ teacherLabel(course) }}
              </span>
              <span
                v-if="activeTab === 'teaching' && course.id === firstCourseId"
                class="codify-course-pin"
              >
                置顶
              </span>
            </div>

            <div class="codify-course-body">
              <h2 class="codify-course-title">
                <span>{{ course.name }}</span>
                <span class="codify-course-code">{{ course.code }}</span>
              </h2>

              <div class="codify-course-meta">
                <div class="codify-course-meta-row">
                  <span>开课单位</span>
                  <span>·</span>
                  <span>Codify 教学空间</span>
                </div>
                <div class="codify-course-meta-row">
                  <span>{{ course.term || '未设置学期' }}</span>
                  <span>·</span>
                  <span>{{ course.classCount }} 个班级</span>
                  <span>·</span>
                  <span>{{ course.studentCount }} 名学生</span>
                </div>
              </div>

              <div class="codify-course-footer">
                <NTag size="small" :bordered="false" type="info">
                  {{
                    course.templateType === 'VUE'
                      ? 'Web 项目实训'
                      : course.templateType === 'JQUERY'
                        ? 'jQuery 项目'
                        : '空白项目'
                  }}
                </NTag>
                <NButton
                  type="primary"
                  size="small"
                  @click="enterWorkspace(course)"
                >
                  进入课程
                </NButton>
              </div>
            </div>
          </article>
        </div>
      </NSpin>
    </div>

    <NModal
      v-model:show="showCreate"
      preset="card"
      title="新建课程"
      class="w-[520px] max-w-[calc(100vw-32px)]"
      :auto-focus="false"
    >
      <NForm label-placement="top">
        <NFormItem label="课程名称" required>
          <NInput v-model:value="createForm.name" placeholder="例如：Linux 核心配置与云计算应用" />
        </NFormItem>
        <NFormItem label="课程编号" required>
          <NInput v-model:value="createForm.code" placeholder="例如：C-LINUX-01" />
        </NFormItem>
        <NFormItem label="学期">
          <NInput v-model:value="createForm.term" placeholder="例如：2026-2027 学年第一学期" />
        </NFormItem>
        <NFormItem label="课程简介">
          <NInput
            v-model:value="createForm.description"
            type="textarea"
            :autosize="{ minRows: 3, maxRows: 5 }"
            placeholder="介绍课程目标、适用对象或实训方向"
          />
        </NFormItem>
      </NForm>
      <template #footer>
        <div class="flex justify-end gap-2">
          <NButton @click="showCreate = false">取消</NButton>
          <NButton type="primary" :loading="creating" @click="createCourse">
            创建课程
          </NButton>
        </div>
      </template>
    </NModal>
  </div>
</template>
