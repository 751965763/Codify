<script setup lang="ts">
/**
 * 课程管理（教师端，Sprint 1）：课程 CRUD、班级管理、选课名单批量导入。
 * 数据范围：教师仅见本人任课课程（由后端 assertCourseManageable 保证）。
 */
defineOptions({ name: 'CourseManage' });

import { computed, onMounted, ref } from 'vue';

import {
  NButton,
  NDrawer,
  NDrawerContent,
  NDropdown,
  NForm,
  NFormItem,
  NInput,
  NModal,
  NPopconfirm,
  NSelect,
  NSpace,
  NTabPane,
  NTabs,
  NTag,
  NUpload,
  useDialog,
  useMessage,
} from 'naive-ui';
import type { UploadFileInfo } from 'naive-ui';

import {
  courseApi,
  type CourseApi,
} from '#/api/codify/course';
import {
  listOrganizations,
  type OrganizationDTO,
} from '#/api/system/organization';

import CourseFormDialog from '../components/CourseFormDialog.vue';
import IconButton from '../../components/IconButton.vue';
import {
  DeleteIcon,
  EditIcon,
  FolderIcon,
  LinkIcon,
  SettingIcon,
  UploadIcon,
  UserMinusIcon,
  UserPlusIcon,
} from '../../icons';
import CourseRepoPanel from './components/CourseRepoPanel.vue';

const dialog = useDialog();
const message = useMessage();

// ===================== 课程列表 =====================
const loading = ref(false);
const courses = ref<CourseApi.CourseDTO[]>([]);

// 课程模板 / IDE 模式选项已移入共享弹窗组件 CourseFormDialog

async function loadCourses() {
  loading.value = true;
  try {
    courses.value = (await courseApi.listVisibleCourses()) ?? [];
    // 并行加载每门课的组织关联，供卡片标签展示
    await Promise.all(
      courses.value.map(async (c) => {
        try {
          linkedOrgs.value[c.id] = (await courseApi.listCourseOrgs(c.id)) ?? [];
        } catch {
          // 单门课程加载失败不影响整体
        }
      }),
    );
  } finally {
    loading.value = false;
  }
}

// ===================== 新增 / 编辑课程 =====================
// 表单与封面选择统一由共享组件 CourseFormDialog 承载（与「我的课程」同一份实现）
const courseModal = ref(false);
const editingCourse = ref<CourseApi.CourseDTO | null>(null);
const courseSubmitting = ref(false);

function openCreate() {
  editingCourse.value = null;
  courseModal.value = true;
}

function openEdit(course: CourseApi.CourseDTO) {
  editingCourse.value = course;
  courseModal.value = true;
}

async function submitCourse(payload: CourseApi.CourseFormPayload) {
  courseSubmitting.value = true;
  try {
    if (editingCourse.value) {
      await courseApi.update(editingCourse.value.id, {
        cover: payload.cover,
        description: payload.description,
        ideMode: payload.ideMode,
        name: payload.name,
        term: payload.term,
        templateType: payload.templateType,
      });
      message.success('课程已更新');
    } else {
      await courseApi.create({
        code: payload.code,
        cover: payload.cover || undefined,
        description: payload.description || undefined,
        ideMode: payload.ideMode,
        name: payload.name,
        term: payload.term || undefined,
        templateType: payload.templateType,
      });
      message.success('课程已创建，您已自动成为任课教师');
    }
    courseModal.value = false;
    await loadCourses();
  } catch {
    // 错误提示由请求拦截器统一处理
  } finally {
    courseSubmitting.value = false;
  }
}

function confirmDelete(course: CourseApi.CourseDTO) {
  dialog.warning({
    title: '删除课程',
    content: `确定删除课程「${course.name}」？课程下的班级与选课关系将被清除，学生工作区将无法进入。`,
    positiveText: '删除',
    negativeText: '取消',
    async onPositiveClick() {
      await courseApi.remove(course.id);
      if (detailCourse.value?.id === course.id) {
        detailShow.value = false;
        detailCourse.value = null;
      }
      message.success('课程已删除');
      await loadCourses();
    },
  });
}

// ===================== 工作区管理（查看 / 删除 / 清空） =====================
const wsModal = ref(false);
const wsCourse = ref<CourseApi.CourseDTO | null>(null);
const wsList = ref<CourseApi.WorkspaceManageDTO[]>([]);
const wsLoading = ref(false);
const wsActing = ref(false);

function formatBytes(bytes?: null | number) {
  const size = Number(bytes ?? 0);
  if (size < 1024) return `${size} B`;
  const units = ['KB', 'MB', 'GB'];
  let value = size / 1024;
  let i = 0;
  while (value >= 1024 && i < units.length - 1) {
    value /= 1024;
    i += 1;
  }
  return `${value.toFixed(value >= 10 ? 0 : 1)} ${units[i]}`;
}

function formatDateTime(text?: null | string) {
  if (!text) return '—';
  return text.replace('T', ' ').slice(0, 16);
}

async function openWorkspaces(course: CourseApi.CourseDTO) {
  wsCourse.value = course;
  wsList.value = [];
  wsModal.value = true;
  await loadWorkspaces();
}

async function loadWorkspaces() {
  if (!wsCourse.value) return;
  wsLoading.value = true;
  try {
    wsList.value =
      (await courseApi.listWorkspaces(wsCourse.value.id)) ?? [];
  } finally {
    wsLoading.value = false;
  }
}

function removeWorkspace(row: CourseApi.WorkspaceManageDTO) {
  const course = wsCourse.value;
  if (!course) return;
  const displayName = row.studentName || row.username || row.namespace;
  const submissionHint =
    row.submissionCount > 0
      ? `该工作区已有 ${row.submissionCount} 条作业提交，提交记录、成绩与附件会保留在作业管理；`
      : '';
  dialog.warning({
    title: '删除工作区',
    content: `确定删除「${displayName}」的工作区（${row.namespace}）？将清除其运行文件与编辑记录，${submissionHint}已同步的代码不受影响，学生重新进入时按课程模板重新初始化。`,
    positiveText: '删除',
    negativeText: '取消',
    async onPositiveClick() {
      wsActing.value = true;
      try {
        await courseApi.deleteWorkspace(course.id, row.id);
        message.success('工作区已删除');
        await loadWorkspaces();
      } finally {
        wsActing.value = false;
      }
    },
  });
}

function clearWorkspaces() {
  const course = wsCourse.value;
  if (!course || wsList.value.length === 0) return;
  const withSubmissions = wsList.value.filter(
    (w) => w.submissionCount > 0,
  ).length;
  dialog.error({
    title: '清空全部工作区',
    content: `将删除本课程 ${wsList.value.length} 个工作区的运行文件与编辑记录。${
      withSubmissions > 0
        ? `其中 ${withSubmissions} 个存在作业提交，提交、成绩与附件仍会保留。`
        : ''
    }此操作不可恢复，确定继续？`,
    positiveText: '全部删除',
    negativeText: '取消',
    async onPositiveClick() {
      wsActing.value = true;
      try {
        const count = await courseApi.clearWorkspaces(course.id);
        message.success(`已清空 ${count} 个工作区`);
        await loadWorkspaces();
      } finally {
        wsActing.value = false;
      }
    },
  });
}

// ===================== 班级与选课（卡片 → 抽屉详情） =====================
const detailShow = ref(false);
const detailCourse = ref<CourseApi.CourseDTO | null>(null);
const classMap = ref<Record<number, CourseApi.ClassDTO[]>>({});
const enrollmentMap = ref<Record<number, CourseApi.EnrollmentDTO[]>>({});
const importModal = ref(false);
const importingCourse = ref<CourseApi.CourseDTO | null>(null);
const importClassId = ref<null | number>(null);
const importText = ref('');
const importing = ref(false);

const classModal = ref(false);
const classCourseId = ref<number | null>(null);
const className = ref('');
const classTerm = ref('');
/** 编辑中的班级；为空表示新增。 */
const editingClass = ref<CourseApi.ClassDTO | null>(null);
const classSubmitting = ref(false);

/** 打开课程卡片详情抽屉，并按需加载班级与选课名单。 */
async function openDetail(course: CourseApi.CourseDTO) {
  detailCourse.value = course;
  detailShow.value = true;
  await loadCourseDetail(course.id);
}

async function loadCourseDetail(courseId: number) {
  const [classes, enrollments] = await Promise.all([
    courseApi.listClasses(courseId),
    courseApi.listEnrollments(courseId),
  ]);
  classMap.value[courseId] = classes ?? [];
  enrollmentMap.value[courseId] = enrollments ?? [];
  await loadCourseOrgs(courseId);
}

function openAddClass(course: CourseApi.CourseDTO) {
  classCourseId.value = course.id;
  editingClass.value = null;
  className.value = '';
  classTerm.value = course.term ?? '';
  classModal.value = true;
}

function openEditClass(course: CourseApi.CourseDTO, cls: CourseApi.ClassDTO) {
  classCourseId.value = course.id;
  editingClass.value = cls;
  className.value = cls.name;
  classTerm.value = cls.term ?? '';
  classModal.value = true;
}

async function submitClass() {
  if (!classCourseId.value || !className.value.trim()) {
    message.error('请填写班级名称');
    return;
  }
  classSubmitting.value = true;
  try {
    if (editingClass.value) {
      await courseApi.updateClass(classCourseId.value, editingClass.value.id, {
        name: className.value.trim(),
        term: classTerm.value,
      });
      message.success('班级已更新');
    } else {
      await courseApi.addClass(classCourseId.value, {
        name: className.value.trim(),
        term: classTerm.value,
      });
      message.success('班级已创建');
    }
    classModal.value = false;
    await loadCourseDetail(classCourseId.value);
    await loadCourses();
  } catch {
    // 拦截器统一处理
  } finally {
    classSubmitting.value = false;
  }
}

function removeClass(course: CourseApi.CourseDTO, cls: CourseApi.ClassDTO) {
  dialog.warning({
    title: '删除班级',
    content: `确认删除班级「${cls.name}」？班内 ${cls.studentCount} 名学生的选课关系会保留，只是解除班级归属；同班小组将转为课程内跨班分组。`,
    positiveText: '删除',
    negativeText: '取消',
    async onPositiveClick() {
      try {
        await courseApi.removeClass(course.id, cls.id);
        message.success('班级已删除');
        await loadCourseDetail(course.id);
        await loadCourses();
      } catch {
        // 拦截器统一处理
      }
    },
  });
}

function openImport(course: CourseApi.CourseDTO) {
  importingCourse.value = course;
  importClassId.value = null;
  importText.value = '';
  importModal.value = true;
}

/** 解析 CSV 文本：支持「用户名」或「学号,用户名」两种格式（FR-01-03）。 */
function parseUsernames(text: string): string[] {
  return text
    .split(/[\r\n;]+/)
    .map((line) => line.trim())
    .filter((line) => line.length > 0)
    .map((line) => {
      const parts = line.split(',');
      // 两列取第二列（用户名），单列取第一列
      const candidate = (parts[1] ?? parts[0] ?? '').trim();
      return candidate;
    })
    .filter((u) => u.length > 0 && !/^学号$/i.test(u));
}

async function submitImport() {
  if (!importingCourse.value) return;
  const usernames = parseUsernames(importText.value);
  if (usernames.length === 0) {
    message.error('未解析到用户名，请检查格式');
    return;
  }
  importing.value = true;
  try {
    const result = await courseApi.importEnrollments(importingCourse.value.id, {
      classId: importClassId.value,
      usernames,
    });
    message.success(
      `导入完成：新增 ${result.imported} 人，跳过（已选） ${result.skipped.length} 人，未找到账号 ${result.notFound.length} 人`,
    );
    if (result.notFound.length > 0) {
      dialog.warning({
        title: '未找到的用户名',
        content: result.notFound.join('、'),
        positiveText: '知道了',
      });
    }
    importModal.value = false;
    await loadCourseDetail(importingCourse.value.id);
  } catch {
    // 拦截器统一处理
  } finally {
    importing.value = false;
  }
}

async function removeEnrollment(course: CourseApi.CourseDTO, row: CourseApi.EnrollmentDTO) {
  await courseApi.removeEnrollment(course.id, row.id);
  message.success(`已移除 ${row.username} 的选课关系`);
  await loadCourseDetail(course.id);
}

function readFileText(files: UploadFileInfo[]): boolean {
  const file = files[0]?.file;
  if (!file) return false;
  const reader = new FileReader();
  reader.onload = () => {
    importText.value = String(reader.result ?? '');
  };
  reader.readAsText(file, 'utf-8');
  return false; // 阻止自动上传
}

// ===================== 课程-组织关联 =====================
const orgModal = ref(false);
const orgCourse = ref<CourseApi.CourseDTO | null>(null);
const allOrgs = ref<OrganizationDTO[]>([]);
const selectedOrgIds = ref<number[]>([]);
const linkedOrgs = ref<Record<number, CourseApi.CourseOrgDTO[]>>({});
const orgSaving = ref(false);
/** 关联组织时同步把未编班学生编入的班级；为空表示不编班。 */
const orgClassId = ref<null | number>(null);

const orgClassOptions = computed(() =>
  (classMap.value[orgCourse.value?.id ?? -1] ?? []).map((c) => ({
    label: `${c.name}（现有 ${c.studentCount} 人）`,
    value: c.id,
  })),
);

/** 课程内尚未编班的学生数，用于提示「关联后人数仍为 0」的原因。 */
function unassignedOf(courseId: number) {
  return (enrollmentMap.value[courseId] ?? []).filter(
    (row) => row.classId === null || row.classId === undefined,
  ).length;
}

const unassignedCount = computed(() => unassignedOf(orgCourse.value?.id ?? -1));

const orgOptions = computed(() =>
  allOrgs.value.map((o) => ({
    label: `${o.name}${o.userCount != null ? `（${o.userCount} 人）` : ''}`,
    value: o.id,
  })),
);

/** 选中组织覆盖的成员总数（用于保存前提示） */
const selectedMemberCount = computed(() =>
  allOrgs.value
    .filter((o) => selectedOrgIds.value.includes(o.id))
    .reduce((sum, o) => sum + (o.userCount ?? 0), 0),
);

async function ensureOrgs() {
  if (allOrgs.value.length === 0) {
    try {
      allOrgs.value = (await listOrganizations()) ?? [];
    } catch {
      // 拦截器统一处理
    }
  }
}

/** 打开组织关联弹窗，载入课程已关联组织。 */
async function openOrgLink(course: CourseApi.CourseDTO) {
  orgCourse.value = course;
  selectedOrgIds.value = [];
  orgClassId.value = null;
  orgModal.value = true;
  await Promise.all([
    ensureOrgs(),
    loadCourseDetail(course.id),
    (async () => {
      try {
        const orgs = (await courseApi.listCourseOrgs(course.id)) ?? [];
        linkedOrgs.value[course.id] = orgs;
        selectedOrgIds.value = orgs.map((o) => o.orgId);
      } catch {
        // 拦截器统一处理
      }
    })(),
  ]);
}

async function submitOrgLink() {
  if (!orgCourse.value) return;
  orgSaving.value = true;
  try {
    const added = await courseApi.setCourseOrgs(
      orgCourse.value.id,
      selectedOrgIds.value,
      orgClassId.value,
    );
    message.success(
      orgClassId.value === null
        ? `组织关联已保存，新增 ${added} 名学生（组织成员已可访问本课程）`
        : `组织关联已保存，新增 ${added} 名学生，未编班学生已编入所选班级`,
    );
    orgModal.value = false;
    await Promise.all([
      loadCourses(),
      loadCourseOrgs(orgCourse.value.id),
      loadCourseDetail(orgCourse.value.id),
    ]);
  } catch {
    // 拦截器统一处理
  } finally {
    orgSaving.value = false;
  }
}

async function loadCourseOrgs(courseId: number) {
  try {
    linkedOrgs.value[courseId] = (await courseApi.listCourseOrgs(courseId)) ?? [];
  } catch {
    // 拦截器统一处理
  }
}

onMounted(loadCourses);
</script>

<template>
  <div class="p-4">
    <div class="mb-4 flex items-center justify-between">
      <div>
        <div class="text-base font-semibold">课程管理</div>
        <div class="mt-0.5 text-xs text-gray-400">
          共 {{ courses.length }} 门课程，点击卡片进入课程管理
        </div>
      </div>
      <NButton type="primary" @click="openCreate">新增课程</NButton>
    </div>

    <div v-if="loading" class="py-16 text-center text-sm text-gray-400">
      加载中…
    </div>

    <div
      v-else-if="courses.length > 0"
      class="grid grid-cols-1 gap-4 md:grid-cols-2 xl:grid-cols-3"
    >
      <div
        v-for="course in courses"
        :key="course.id"
        class="group relative flex cursor-pointer flex-col overflow-hidden rounded-xl border border-gray-200 bg-white shadow-sm transition duration-150 hover:-translate-y-0.5 hover:border-blue-300 hover:shadow-md dark:border-gray-700 dark:bg-gray-800 dark:hover:border-blue-700"
        @click="openDetail(course)"
      >
        <div class="h-1 w-full bg-gradient-to-r from-blue-500 via-cyan-400 to-emerald-400" />
        <div class="flex flex-1 flex-col gap-3 p-4">
          <div class="flex items-start justify-between gap-2">
            <div class="min-w-0">
              <div class="truncate text-base font-semibold" :title="course.name">
                {{ course.name }}
              </div>
              <div class="mt-1.5 flex flex-wrap items-center gap-1.5">
                <NTag size="small" type="info">{{ course.code }}</NTag>
                <NTag size="small" :bordered="false">{{ course.term || '未设学期' }}</NTag>
                <NTag
                  size="small"
                  :bordered="false"
                  :type="course.ideMode === 'CODE_SERVER' ? 'success' : 'default'"
                >
                  {{ course.ideMode === 'CODE_SERVER' ? '容器 IDE' : '内置编辑器' }}
                </NTag>
                <NTag
                  v-if="(linkedOrgs[course.id] ?? []).length > 0"
                  size="small"
                  type="warning"
                  :bordered="false"
                >
                  已关联 {{ (linkedOrgs[course.id] ?? []).length }} 个组织
                </NTag>
              </div>
            </div>
            <NDropdown
              :options="[{ key: 'delete', label: '删除课程' }]"
              @select="confirmDelete(course)"
            >
              <NButton size="tiny" quaternary circle @click.stop>⋯</NButton>
            </NDropdown>
          </div>

          <div class="line-clamp-2 min-h-9 text-xs leading-relaxed text-gray-500 dark:text-gray-400">
            {{ course.description || '暂无课程简介' }}
          </div>

          <div class="mt-auto flex items-center gap-5 border-t border-gray-100 pt-3 text-xs text-gray-500 dark:border-gray-700 dark:text-gray-400">
            <span>
              <span class="text-lg font-semibold text-gray-800 dark:text-gray-100">{{ course.studentCount }}</span>
              学生
            </span>
            <span>
              <span class="text-lg font-semibold text-gray-800 dark:text-gray-100">{{ course.classCount }}</span>
              班级
            </span>
            <span class="ml-auto text-blue-500 opacity-0 transition group-hover:opacity-100">
              进入管理 →
            </span>
          </div>

          <div class="flex flex-wrap items-center gap-1">
            <IconButton
              :icon="SettingIcon"
              tooltip="进入管理"
              type="primary"
              @click.stop="openDetail(course)"
            />
            <IconButton
              :icon="EditIcon"
              tooltip="编辑课程"
              @click.stop="openEdit(course)"
            />
            <IconButton
              :icon="UserPlusIcon"
              tooltip="新增班级"
              @click.stop="openAddClass(course)"
            />
            <IconButton
              :icon="UploadIcon"
              tooltip="导入名单"
              @click.stop="openImport(course)"
            />
            <IconButton
              :icon="FolderIcon"
              tooltip="工作区管理"
              @click.stop="openWorkspaces(course)"
            />
            <IconButton
              :icon="LinkIcon"
              tooltip="关联组织"
              type="warning"
              @click.stop="openOrgLink(course)"
            />
          </div>
        </div>
      </div>
    </div>

    <div v-else class="mt-16 text-center text-gray-400">
      <div class="mb-3 text-sm">暂无课程，点击右上角「新增课程」开始</div>
      <NButton size="small" type="primary" ghost @click="openCreate">新增课程</NButton>
    </div>

    <!-- 课程详情抽屉：班级 / 选课名单 -->
    <NDrawer v-model:show="detailShow" placement="right" :width="720">
      <NDrawerContent
        :title="detailCourse?.name || '课程管理'"
        closable
      >
        <template v-if="detailCourse">
          <div class="mb-4 flex flex-wrap items-center gap-2">
            <NTag size="small" type="info">{{ detailCourse.code }}</NTag>
            <NTag size="small">{{ detailCourse.term || '未设学期' }}</NTag>
            <NTag size="small" :bordered="false">
              {{ detailCourse.studentCount }} 名学生 / {{ detailCourse.classCount }} 个班级
            </NTag>
            <NSpace class="ml-auto">
              <IconButton
                :icon="EditIcon"
                tooltip="编辑课程"
                @click="openEdit(detailCourse)"
              />
              <IconButton
                :icon="UserPlusIcon"
                tooltip="新增班级"
                type="primary"
                @click="openAddClass(detailCourse)"
              />
              <IconButton
                :icon="UploadIcon"
                tooltip="导入选课名单"
                @click="openImport(detailCourse)"
              />
              <IconButton
                :icon="LinkIcon"
                tooltip="关联组织"
                type="warning"
                @click="openOrgLink(detailCourse)"
              />
            </NSpace>
          </div>

          <NTabs type="line" animated>
            <NTabPane name="classes" tab="班级与名单">
              <!-- 组织关联区块 -->
          <div class="mb-4 rounded-lg border border-amber-200 bg-amber-50/60 p-3 dark:border-amber-900 dark:bg-amber-950/30">
            <div class="mb-2 flex items-center justify-between">
              <div class="text-sm font-medium">
                组织关联
                <span class="ml-1 text-xs font-normal text-gray-500">
                  关联后组织内成员自动成为本课程学生
                </span>
              </div>
              <NButton size="tiny" quaternary type="primary" @click="openOrgLink(detailCourse)">
                管理关联
              </NButton>
            </div>
            <div v-if="(linkedOrgs[detailCourse.id] ?? []).length > 0" class="flex flex-wrap gap-1.5">
              <NTag
                v-for="o in linkedOrgs[detailCourse.id] ?? []"
                :key="o.orgId"
                size="small"
                type="warning"
                :bordered="false"
              >
                {{ o.orgName }} · {{ o.memberCount }} 人
              </NTag>
            </div>
            <div v-else class="text-xs text-gray-400">
              尚未关联组织，点击「管理关联」选择组织后，其成员即可访问本课程
            </div>
          </div>

          <!-- 班级表格 -->
          <div class="mb-4">
            <div class="mb-2 flex items-center justify-between">
              <span class="text-sm font-medium">班级</span>
              <span
                v-if="unassignedOf(detailCourse.id) > 0"
                class="text-xs text-amber-600 dark:text-amber-400"
              >
                另有 {{ unassignedOf(detailCourse.id) }} 名学生未编班，班级人数不计入
              </span>
            </div>
            <table class="w-full border border-gray-200 text-sm dark:border-gray-700">
              <thead class="bg-gray-50 text-left dark:bg-gray-800">
                <tr>
                  <th class="border-b border-gray-200 px-3 py-2 dark:border-gray-700">班级名称</th>
                  <th class="border-b border-gray-200 px-3 py-2 dark:border-gray-700">学期</th>
                  <th class="border-b border-gray-200 px-3 py-2 dark:border-gray-700">人数</th>
                  <th class="border-b border-gray-200 px-3 py-2 dark:border-gray-700">操作</th>
                </tr>
              </thead>
              <tbody>
                <tr
                  v-for="cls in classMap[detailCourse.id] ?? []"
                  :key="cls.id"
                  class="border-b border-gray-100 dark:border-gray-800"
                >
                  <td class="px-3 py-2">{{ cls.name }}</td>
                  <td class="px-3 py-2">{{ cls.term || '-' }}</td>
                  <td class="px-3 py-2">{{ cls.studentCount }}</td>
                  <td class="px-3 py-2">
                    <div class="flex items-center gap-1">
                      <IconButton
                        size="tiny"
                        :icon="EditIcon"
                        tooltip="编辑班级"
                        type="primary"
                        @click="openEditClass(detailCourse, cls)"
                      />
                      <IconButton
                        size="tiny"
                        :icon="DeleteIcon"
                        tooltip="删除班级"
                        type="error"
                        @click="removeClass(detailCourse, cls)"
                      />
                    </div>
                  </td>
                </tr>
                <tr v-if="(classMap[detailCourse.id] ?? []).length === 0">
                  <td colspan="4" class="px-3 py-4 text-center text-gray-400">
                    暂无班级，请先「新增班级」再导入选课名单
                  </td>
                </tr>
              </tbody>
            </table>
          </div>

          <!-- 选课名单表格 -->
          <div>
            <div class="mb-2 text-sm font-medium">选课名单</div>
            <table class="w-full border border-gray-200 text-sm dark:border-gray-700">
              <thead class="bg-gray-50 text-left dark:bg-gray-800">
                <tr>
                  <th class="border-b border-gray-200 px-3 py-2 dark:border-gray-700">用户名</th>
                  <th class="border-b border-gray-200 px-3 py-2 dark:border-gray-700">姓名</th>
                  <th class="border-b border-gray-200 px-3 py-2 dark:border-gray-700">班级</th>
                  <th class="border-b border-gray-200 px-3 py-2 dark:border-gray-700">选课时间</th>
                  <th class="border-b border-gray-200 px-3 py-2 dark:border-gray-700">操作</th>
                </tr>
              </thead>
              <tbody>
                <tr
                  v-for="row in enrollmentMap[detailCourse.id] ?? []"
                  :key="row.id"
                  class="border-b border-gray-100 dark:border-gray-800"
                >
                  <td class="px-3 py-2">{{ row.username }}</td>
                  <td class="px-3 py-2">{{ row.nickname || '-' }}</td>
                  <td class="px-3 py-2">{{ row.className || '-' }}</td>
                  <td class="px-3 py-2">{{ row.enrolledAt }}</td>
                  <td class="px-3 py-2">
                    <NPopconfirm @positive-click="removeEnrollment(detailCourse, row)">
                      <template #trigger>
                        <IconButton
                          size="tiny"
                          :icon="UserMinusIcon"
                          tooltip="移除选课"
                          type="error"
                        />
                      </template>
                      确认移除该学生的选课关系？
                    </NPopconfirm>
                  </td>
                </tr>
                <tr v-if="(enrollmentMap[detailCourse.id] ?? []).length === 0">
                  <td colspan="5" class="px-3 py-4 text-center text-gray-400">
                    暂无学生选课
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
            </NTabPane>
            <NTabPane name="repo" tab="版本库">
              <CourseRepoPanel :course-id="detailCourse.id" />
            </NTabPane>
          </NTabs>
        </template>
      </NDrawerContent>
    </NDrawer>

    <!-- 新增/编辑课程：与「我的课程」共用同一弹窗组件 -->
    <CourseFormDialog
      v-model:show="courseModal"
      :course="editingCourse"
      :submitting="courseSubmitting"
      @submit="submitCourse"
    />

    <!-- 新增/编辑班级 -->
    <NModal
      v-model:show="classModal"
      preset="card"
      :title="editingClass ? '编辑班级' : '新增班级'"
      style="width: 420px"
    >
      <NForm label-placement="left" label-width="80">
        <NFormItem label="班级名称">
          <NInput v-model:value="className" placeholder="如 25软件技术1班" />
        </NFormItem>
        <NFormItem label="学期">
          <NInput v-model:value="classTerm" placeholder="如 2026春" />
        </NFormItem>
      </NForm>
      <template #footer>
        <NSpace justify="end">
          <NButton @click="classModal = false">取消</NButton>
          <NButton type="primary" :loading="classSubmitting" @click="submitClass">
            保存
          </NButton>
        </NSpace>
      </template>
    </NModal>

    <!-- 导入选课名单 -->
    <NModal
      v-model:show="importModal"
      preset="card"
      title="批量导入选课名单"
      style="width: 560px"
    >
      <div class="mb-2 text-xs text-gray-500">
        支持两种格式（每行一条）：
        <div class="pl-4 font-mono">student02</div>
        <div class="pl-4 font-mono">2026001,student02</div>
        也可直接上传 CSV 文件（取第二列用户名）。
      </div>
      <NSelect
        v-model:value="importClassId"
        class="mb-3"
        clearable
        placeholder="编入班级（可选）"
        :options="(classMap[importingCourse?.id ?? -1] ?? []).map((c) => ({ label: c.name, value: c.id }))"
      />
      <NUpload
        class="mb-2"
        :max="1"
        :default-upload="false"
        accept=".csv,.txt"
        @update:file-list="readFileText"
      >
        <NButton size="small">选择 CSV 文件</NButton>
      </NUpload>
      <NInput
        v-model:value="importText"
        type="textarea"
        :rows="8"
        placeholder="或在此粘贴名单（每行一条）"
      />
      <template #footer>
        <NSpace justify="end">
          <NButton @click="importModal = false">取消</NButton>
          <NButton type="primary" :loading="importing" @click="submitImport">
            导入
          </NButton>
        </NSpace>
      </template>
    </NModal>

    <!-- 课程关联组织 -->
    <NModal
      v-model:show="orgModal"
      preset="card"
      :title="`关联组织 · ${orgCourse?.name ?? ''}`"
      style="width: 520px"
    >
      <div class="mb-3 rounded-md bg-blue-50 p-3 text-xs leading-relaxed text-blue-900 dark:bg-blue-950/40 dark:text-blue-200">
        选择组织后，组织内所有启用用户将自动成为本课程学生，可直接访问课程内容。
        取消勾选不会移除已产生的选课关系（避免误伤已编班学生）。
      </div>
      <div class="mb-1 text-xs text-gray-500">选择组织（可多选）</div>
      <NSelect
        v-model:value="selectedOrgIds"
        multiple
        clearable
        filterable
        placeholder="搜索并选择组织"
        :options="orgOptions"
        :max-tag-count="6"
      />
      <div class="mt-3 flex items-center gap-1 text-xs text-gray-500">
        <span class="font-medium text-gray-700 dark:text-gray-300">已选 {{ selectedOrgIds.length }} 个组织</span>
        <span>·</span>
        <span>覆盖约 {{ selectedMemberCount }} 名成员</span>
      </div>

      <div class="mb-1 mt-4 text-xs text-gray-500">编入班级（可选）</div>
      <NSelect
        v-model:value="orgClassId"
        clearable
        placeholder="不选表示暂不编班"
        :options="orgClassOptions"
      />
      <div class="mt-1 text-xs text-gray-400">
        <template v-if="orgClassOptions.length === 0">
          该课程还没有班级，请先在「班级与名单」里新增班级。
        </template>
        <template v-else-if="unassignedCount > 0">
          当前有 {{ unassignedCount }} 名学生未编班（组织关联写入的选课记录默认不带班级），
          选中班级后保存即可把他们编入，已编班的学生不会被改动。
        </template>
        <template v-else>课程内学生都已编班，选中班级不会改动现有归属。</template>
      </div>
      <template #footer>
        <NSpace justify="end">
          <NButton @click="orgModal = false">取消</NButton>
          <NButton type="primary" :loading="orgSaving" @click="submitOrgLink">
            保存关联
          </NButton>
        </NSpace>
      </template>
    </NModal>

    <!-- 工作区管理 -->
    <NModal
      v-model:show="wsModal"
      preset="card"
      :title="`工作区管理 · ${wsCourse?.name ?? ''}`"
      style="width: 880px"
    >
      <div class="mb-3 flex items-center justify-between">
        <span class="text-sm text-gray-500">共 {{ wsList.length }} 个工作区</span>
        <NButton
          size="small"
          type="error"
          ghost
          :disabled="wsList.length === 0"
          :loading="wsActing"
          @click="clearWorkspaces"
        >
          全部清空
        </NButton>
      </div>
      <div class="max-h-[60vh] overflow-auto">
        <table class="w-full border border-gray-200 text-sm dark:border-gray-700">
          <thead class="bg-gray-50 text-left dark:bg-gray-800">
            <tr>
              <th class="border-b border-gray-200 px-3 py-2 dark:border-gray-700">学生</th>
              <th class="border-b border-gray-200 px-3 py-2 dark:border-gray-700">命名空间</th>
              <th class="border-b border-gray-200 px-3 py-2 dark:border-gray-700">提交</th>
              <th class="border-b border-gray-200 px-3 py-2 dark:border-gray-700">大小</th>
              <th class="border-b border-gray-200 px-3 py-2 dark:border-gray-700">最后活跃</th>
              <th class="border-b border-gray-200 px-3 py-2 dark:border-gray-700">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr
              v-for="row in wsList"
              :key="row.id"
              class="border-b border-gray-100 dark:border-gray-800"
            >
              <td class="px-3 py-2">
                <div>{{ row.studentName || '—' }}</div>
                <div class="text-xs text-gray-400">{{ row.username || `用户 ${row.userId}` }}</div>
              </td>
              <td class="px-3 py-2 font-mono text-xs text-gray-500">{{ row.namespace }}</td>
              <td class="px-3 py-2">
                <NTag
                  size="small"
                  :type="row.submissionCount > 0 ? 'warning' : 'default'"
                  :bordered="false"
                >
                  {{ row.submissionCount }}
                </NTag>
              </td>
              <td class="px-3 py-2 text-xs">{{ formatBytes(row.sizeBytes) }}</td>
              <td class="px-3 py-2 text-xs">{{ formatDateTime(row.lastActiveAt) }}</td>
              <td class="px-3 py-2">
                <IconButton
                  size="tiny"
                  :icon="DeleteIcon"
                  tooltip="删除工作区"
                  type="error"
                  :loading="wsActing"
                  @click="removeWorkspace(row)"
                />
              </td>
            </tr>
            <tr v-if="!wsLoading && wsList.length === 0">
              <td colspan="6" class="px-3 py-6 text-center text-gray-400">
                该课程暂无工作区
              </td>
            </tr>
            <tr v-if="wsLoading">
              <td colspan="6" class="px-3 py-6 text-center text-gray-400">加载中…</td>
            </tr>
          </tbody>
        </table>
      </div>
      <template #footer>
        <NSpace justify="end">
          <NButton @click="wsModal = false">关闭</NButton>
          <NButton type="primary" :loading="wsLoading" @click="loadWorkspaces">
            刷新
          </NButton>
        </NSpace>
      </template>
    </NModal>
  </div>
</template>
