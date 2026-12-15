<script setup lang="ts">
/**
 * 学生分组（V1.2 G1，教师端）。
 *
 * 课程内建组、成员增删、组长设置与归档；同一课程内一名学生只能属于一个小组。
 * 小组只作为作业发布（G2）与评分（G3）的维度，不共享工作区。
 */
defineOptions({ name: 'StudentGroupPage' });

import { computed, h, onMounted, reactive, ref } from 'vue';

import {
  NButton,
  NCard,
  NDataTable,
  NDrawer,
  NDrawerContent,
  NEmpty,
  NForm,
  NFormItem,
  NInput,
  NModal,
  NPopconfirm,
  NSelect,
  NSpace,
  NSpin,
  NTag,
  useDialog,
  useMessage,
} from 'naive-ui';
import type { DataTableColumns } from 'naive-ui';

import { courseApi, type CourseApi } from '#/api/codify/course';
import { groupApi, type GroupApi } from '#/api/codify/group';

const message = useMessage();
const dialog = useDialog();

// ===================== 课程与小组列表 =====================
const courseLoading = ref(false);
const courses = ref<CourseApi.CourseDTO[]>([]);
const courseId = ref<null | number>(null);

const groupLoading = ref(false);
const groups = ref<GroupApi.GroupDTO[]>([]);

const courseOptions = computed(() =>
  courses.value.map((course) => ({
    label: `${course.name}（${course.code}）`,
    value: course.id,
  })),
);

const classByCourse = ref<Record<number, CourseApi.ClassDTO[]>>({});

const classOptions = computed(() => {
  const course = courses.value.find((item) => item.id === courseId.value);
  return (classByCourse.value[course?.id ?? -1] ?? []).map((item) => ({
    label: item.name,
    value: item.id,
  }));
});

async function loadCourses() {
  courseLoading.value = true;
  try {
    courses.value = (await courseApi.listVisibleCourses()) ?? [];
    if (courses.value.length > 0 && courseId.value === null) {
      courseId.value = courses.value[0]!.id;
      await loadGroups();
    }
  } finally {
    courseLoading.value = false;
  }
}

async function loadGroups() {
  if (courseId.value === null) {
    return;
  }
  groupLoading.value = true;
  try {
    groups.value = (await groupApi.listGroups(courseId.value)) ?? [];
    if (!classByCourse.value[courseId.value]) {
      classByCourse.value[courseId.value] =
        (await courseApi.listClasses(courseId.value)) ?? [];
    }
  } finally {
    groupLoading.value = false;
  }
}

function onCourseChange(value: null | number) {
  courseId.value = value;
  groups.value = [];
  void loadGroups();
}

// ===================== 新增 / 编辑小组 =====================
const formModal = ref(false);
const editing = ref<GroupApi.GroupDTO | null>(null);
const submitting = ref(false);
const form = reactive({
  classId: null as null | number,
  description: '',
  name: '',
});

function openCreate() {
  if (courseId.value === null) {
    message.warning('请先选择课程');
    return;
  }
  editing.value = null;
  Object.assign(form, { classId: null, description: '', name: '' });
  formModal.value = true;
}

function openEdit(group: GroupApi.GroupDTO) {
  editing.value = group;
  Object.assign(form, {
    classId: group.classId,
    description: group.description ?? '',
    name: group.name,
  });
  formModal.value = true;
}

async function submitGroup() {
  if (courseId.value === null) {
    return;
  }
  if (!form.name.trim()) {
    message.warning('请填写小组名称');
    return;
  }
  submitting.value = true;
  try {
    if (editing.value) {
      await groupApi.updateGroup(editing.value.id, {
        classId: form.classId,
        description: form.description,
        name: form.name.trim(),
      });
      message.success('小组已更新');
    } else {
      await groupApi.createGroup(courseId.value, {
        classId: form.classId,
        description: form.description,
        name: form.name.trim(),
      });
      message.success('小组已创建');
    }
    formModal.value = false;
    await loadGroups();
  } finally {
    submitting.value = false;
  }
}

async function archiveGroup(group: GroupApi.GroupDTO) {
  await groupApi.updateGroup(group.id, { status: group.status === 1 ? 0 : 1 });
  message.success(group.status === 1 ? '小组已归档' : '小组已启用');
  await loadGroups();
}

function removeGroup(group: GroupApi.GroupDTO) {
  dialog.warning({
    title: '删除小组',
    content: `确认删除「${group.name}」？已发布作业或已有评分记录的小组只能归档。`,
    positiveText: '删除',
    negativeText: '取消',
    onPositiveClick: async () => {
      try {
        await groupApi.deleteGroup(group.id);
        message.success('小组已删除');
        await loadGroups();
      } catch (error) {
        message.error(error instanceof Error ? error.message : '删除失败');
      }
    },
  });
}

/** 表格行键必须使用函数，避免索引键导致勾选与展开错位 */
const groupRowKey = (row: GroupApi.GroupDTO) => row.id;
const memberRowKey = (row: GroupApi.GroupMemberDTO) => row.userId;

// ===================== 成员抽屉 =====================
const memberDrawer = ref(false);
const memberLoading = ref(false);
const activeGroup = ref<GroupApi.GroupDTO | null>(null);
const members = ref<GroupApi.GroupMemberDTO[]>([]);
const ungrouped = ref<GroupApi.UngroupedStudentDTO[]>([]);
/** 待加入小组的学生（表格勾选），比多选下拉在几十人的名单上更好操作 */
const pickedUserIds = ref<number[]>([]);
const adding = ref(false);

const ungroupedColumns = computed<
  DataTableColumns<GroupApi.UngroupedStudentDTO>
>(() => [
  { type: 'selection' },
  { key: 'username', title: '账号', width: 120 },
  {
    key: 'nickname',
    render: (row) => row.nickname || '—',
    title: '姓名',
    width: 110,
  },
  {
    key: 'className',
    render: (row) => row.className ?? '—',
    title: '班级',
    width: 120,
  },
]);

const ungroupedRowKey = (row: GroupApi.UngroupedStudentDTO) => row.userId;

function onPickStudents(keys: Array<number | string>) {
  pickedUserIds.value = keys.map((key) => Number(key));
}

async function openMembers(group: GroupApi.GroupDTO) {
  activeGroup.value = group;
  memberDrawer.value = true;
  pickedUserIds.value = [];
  await Promise.all([loadMembers(group.id), loadUngrouped()]);
}

async function loadMembers(groupId: number) {
  memberLoading.value = true;
  try {
    members.value = (await groupApi.listMembers(groupId)) ?? [];
  } finally {
    memberLoading.value = false;
  }
}

async function loadUngrouped() {
  if (courseId.value === null) {
    return;
  }
  ungrouped.value = (await groupApi.listUngroupedStudents(courseId.value)) ?? [];
}

async function addSelected() {
  if (!activeGroup.value || pickedUserIds.value.length === 0) {
    return;
  }
  adding.value = true;
  try {
    const result = await groupApi.addMembers(
      activeGroup.value.id,
      pickedUserIds.value,
    );
    const skipped = [
      result.notEnrolled.length > 0
        ? `${result.notEnrolled.length} 人未选该课程`
        : '',
      result.alreadyGrouped.length > 0
        ? `${result.alreadyGrouped.length} 人已在其他小组`
        : '',
    ].filter(Boolean);
    message.success(
      skipped.length > 0
        ? `已加入 ${result.added} 人；${skipped.join('，')}未加入`
        : `已加入 ${result.added} 人`,
    );
    pickedUserIds.value = [];
    await Promise.all([loadMembers(activeGroup.value.id), loadUngrouped()]);
    await loadGroups();
  } finally {
    adding.value = false;
  }
}

async function removeMember(userId: number) {
  if (!activeGroup.value) {
    return;
  }
  await groupApi.removeMember(activeGroup.value.id, userId);
  message.success('已移除成员');
  await Promise.all([loadMembers(activeGroup.value.id), loadUngrouped()]);
  await loadGroups();
}

async function makeLeader(userId: number) {
  if (!activeGroup.value) {
    return;
  }
  await groupApi.setLeader(activeGroup.value.id, userId);
  message.success('已设置组长');
  await loadMembers(activeGroup.value.id);
  await loadGroups();
}

const memberColumns = computed<DataTableColumns<GroupApi.GroupMemberDTO>>(() => [
  { key: 'username', title: '账号', width: 120 },
  {
    key: 'nickname',
    render: (row) => row.nickname || '—',
    title: '姓名',
    width: 110,
  },
  {
    key: 'className',
    render: (row) => row.className ?? '—',
    title: '班级',
    width: 120,
  },
  {
    key: 'memberRole',
    render: (row) =>
      row.memberRole === 'LEADER'
        ? h(NTag, { size: 'small', type: 'success' }, { default: () => '组长' })
        : h(NTag, { size: 'small' }, { default: () => '组员' }),
    title: '角色',
    width: 80,
  },
  {
    key: 'actions',
    render: (row) =>
      h(NSpace, { size: 4 }, {
        default: () => [
          h(
            NButton,
            {
              disabled: row.memberRole === 'LEADER',
              onClick: () => makeLeader(row.userId),
              size: 'tiny',
            },
            { default: () => '设为组长' },
          ),
          h(
            NPopconfirm,
            {
              onPositiveClick: () => removeMember(row.userId),
            },
            {
              default: () => '确认移除该成员？',
              trigger: () =>
                h(NButton, { size: 'tiny', type: 'error' }, { default: () => '移除' }),
            },
          ),
        ],
      }),
    title: '操作',
  },
]);

// ===================== 小组表格 =====================
const columns = computed<DataTableColumns<GroupApi.GroupDTO>>(() => [
  { key: 'name', title: '小组', width: 150 },
  {
    key: 'className',
    render: (row) => row.className ?? '跨班',
    title: '班级',
    width: 130,
  },
  {
    key: 'leaderName',
    render: (row) => row.leaderName ?? '未设置',
    title: '组长',
    width: 110,
  },
  { key: 'memberCount', title: '组员数', width: 90 },
  {
    key: 'status',
    render: (row) =>
      row.status === 1
        ? h(NTag, { size: 'small', type: 'success' }, { default: () => '启用' })
        : h(NTag, { size: 'small' }, { default: () => '已归档' }),
    title: '状态',
    width: 90,
  },
  {
    key: 'actions',
    render: (row) =>
      h(NSpace, { size: 4 }, {
        default: () => [
          h(
            NButton,
            { onClick: () => openMembers(row), size: 'tiny', type: 'primary' },
            { default: () => '成员' },
          ),
          h(
            NButton,
            { onClick: () => openEdit(row), size: 'tiny' },
            { default: () => '编辑' },
          ),
          h(
            NButton,
            { onClick: () => archiveGroup(row), size: 'tiny' },
            { default: () => (row.status === 1 ? '归档' : '启用') },
          ),
          h(
            NButton,
            { onClick: () => removeGroup(row), size: 'tiny', type: 'error' },
            { default: () => '删除' },
          ),
        ],
      }),
    title: '操作',
    width: 260,
  },
]);

onMounted(loadCourses);
</script>

<template>
  <div class="p-4">
    <!-- 课程选择条：小组按课程隔离，课程固定在页面最顶端 -->
    <div
      class="mb-3 flex flex-wrap items-center gap-2 rounded-lg border border-gray-200 bg-gray-50/60 px-3 py-2 dark:border-gray-700 dark:bg-gray-800/40"
    >
      <span class="whitespace-nowrap text-sm text-gray-500">课程</span>
      <n-select
        v-model:value="courseId"
        :loading="courseLoading"
        :options="courseOptions"
        placeholder="选择课程"
        style="width: 260px"
        @update:value="onCourseChange"
      />
      <n-button type="primary" @click="openCreate">新建小组</n-button>
    </div>

    <div class="mb-4">
      <div class="text-base font-semibold">学生分组</div>
      <div class="mt-1 text-xs text-gray-500">
        同一课程内一名学生只能属于一个小组；小组不共享工作区，仅用于作业发布与评分。
      </div>
    </div>

    <n-card :bordered="false">
      <n-spin :show="groupLoading">
        <n-data-table
          v-if="groups.length > 0"
          :columns="columns"
          :data="groups"
          :row-key="groupRowKey"
          size="small"
        />
        <n-empty v-else description="该课程还没有分组" />
      </n-spin>
    </n-card>

    <n-modal
      v-model:show="formModal"
      :title="editing ? '编辑小组' : '新建小组'"
      preset="card"
      style="width: 520px"
    >
      <n-form label-placement="left" label-width="80">
        <n-form-item label="小组名称" required>
          <n-input v-model:value="form.name" maxlength="64" placeholder="如：第 1 组" />
        </n-form-item>
        <n-form-item label="所属班级">
          <n-select
            v-model:value="form.classId"
            :options="classOptions"
            clearable
            placeholder="不选表示课程内跨班分组"
          />
        </n-form-item>
        <n-form-item label="小组说明">
          <n-input
            v-model:value="form.description"
            :rows="2"
            maxlength="255"
            type="textarea"
          />
        </n-form-item>
      </n-form>
      <template #footer>
        <n-space justify="end">
          <n-button @click="formModal = false">取消</n-button>
          <n-button :loading="submitting" type="primary" @click="submitGroup">
            保存
          </n-button>
        </n-space>
      </template>
    </n-modal>

    <n-drawer v-model:show="memberDrawer" width="min(880px, 94vw)">
      <n-drawer-content closable>
        <template #header>
          <div class="group-drawer-title">
            <span>小组成员 · {{ activeGroup?.name ?? '' }}</span>
            <span class="group-drawer-sub">共 {{ members.length }} 人</span>
          </div>
        </template>

        <section class="group-panel">
          <div class="group-panel__head">
            <span class="group-panel__title">可加入的学生</span>
            <span class="group-panel__hint">
              勾选后点「加入小组」；一名学生在同一课程内只能属于一个小组
            </span>
          </div>
          <n-data-table
            v-if="ungrouped.length > 0"
            :checked-row-keys="pickedUserIds"
            :columns="ungroupedColumns"
            :data="ungrouped"
            :max-height="220"
            :row-key="ungroupedRowKey"
            size="small"
            @update:checked-row-keys="onPickStudents"
          />
          <n-empty
            v-else
            description="暂无可加入的学生（都已分组或未选本课程）"
            size="small"
          />
          <div class="group-panel__foot">
            <n-button
              :disabled="pickedUserIds.length === 0"
              :loading="adding"
              type="primary"
              @click="addSelected"
            >
              加入小组{{
                pickedUserIds.length > 0 ? `（${pickedUserIds.length}）` : ''
              }}
            </n-button>
            <n-button
              v-if="pickedUserIds.length > 0"
              quaternary
              @click="pickedUserIds = []"
            >
              清空勾选
            </n-button>
          </div>
        </section>

        <section class="group-panel">
          <div class="group-panel__head">
            <span class="group-panel__title">当前成员</span>
            <span class="group-panel__hint">组长用于作业与评分时的标识，不共享工作区</span>
          </div>
          <n-spin :show="memberLoading">
            <n-data-table
              v-if="members.length > 0"
              :columns="memberColumns"
              :data="members"
              :row-key="memberRowKey"
              size="small"
            />
            <n-empty v-else description="该小组还没有成员" />
          </n-spin>
        </section>
      </n-drawer-content>
    </n-drawer>
  </div>
</template>

<style scoped>
.group-drawer-title {
  display: flex;
  align-items: baseline;
  gap: 10px;
  font-size: 16px;
  font-weight: 600;
}

.group-drawer-sub {
  color: var(--codify-muted, #64748b);
  font-size: 12px;
  font-weight: 400;
}

.group-panel + .group-panel {
  margin-top: 18px;
}

.group-panel__head {
  display: flex;
  align-items: baseline;
  gap: 10px;
  margin-bottom: 8px;
}

.group-panel__title {
  font-size: 14px;
  font-weight: 600;
}

.group-panel__hint {
  color: var(--codify-muted, #64748b);
  font-size: 12px;
}

.group-panel__foot {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 10px;
}

@media (max-width: 640px) {
  .group-panel__head {
    flex-direction: column;
    gap: 2px;
  }
}
</style>
