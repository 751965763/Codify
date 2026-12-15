<script setup lang="ts">
/**
 * 教师作业管理与批改（Sprint 4，FR-05-01/04/05/06）：
 * 作业 CRUD + 全班提交列表 + 成绩评语 + 只读页面复现 + 归档下载 + 多次提交版本对比。
 */
import { computed, onMounted, ref } from 'vue';

import dayjs from 'dayjs';
import {
  NButton,
  NDatePicker,
  NDrawer,
  NDrawerContent,
  NInput,
  NInputNumber,
  NModal,
  NPopconfirm,
  NRadioButton,
  NRadioGroup,
  NSelect,
  NSwitch,
  NTabPane,
  NTabs,
  NTag,
  useDialog,
  useMessage,
} from 'naive-ui';

import {
  assignmentApi,
  type AssignmentApi,
} from '#/api/codify/assignment';
import {
  attachmentApi,
  type AttachmentApi,
} from '#/api/codify/attachment';
import { courseApi } from '#/api/codify/course';
import { groupApi, type GroupApi } from '#/api/codify/group';
import type { SnapshotApi } from '#/api/codify/snapshot';
import { markdownExcerpt } from '#/utils/markdown';
import IconButton from '../../../components/IconButton.vue';
import {
  CompareIcon,
  DeleteIcon,
  DownloadIcon,
  EditIcon,
  ExportIcon,
  EyeIcon,
  GitBranchIcon,
  ListIcon,
  PaperclipIcon,
  RefreshIcon,
  RocketIcon,
  SaveIcon,
  UnlinkIcon,
} from '../../../icons';
import AttachmentPreview from '#/views/codify/components/AttachmentPreview.vue';
import MarkdownEditor from '#/views/codify/components/MarkdownEditor.vue';
import MarkdownView from '#/views/codify/components/MarkdownView.vue';
import GiteaBranchBrowser from '#/views/codify/course/manage/components/GiteaBranchBrowser.vue';
import SnapshotDiffModal from '#/views/codify/workspace/components/SnapshotDiffModal.vue';

const props = defineProps<{ courseId: number }>();

const message = useMessage();
const dialog = useDialog();

// ===================== 作业列表 =====================
const loading = ref(false);
const assignments = ref<AssignmentApi.AssignmentWithCount[]>([]);
/** 正在切换发布状态的作业 id（按钮 loading） */
const publishingId = ref<null | number>(null);
const publishedCount = computed(
  () => assignments.value.filter((a) => a.status === 1).length,
);

async function load() {
  loading.value = true;
  try {
    assignments.value = (await assignmentApi.listByCourse(props.courseId)) ?? [];
  } finally {
    loading.value = false;
  }
}

// ===================== 作业创建/编辑 =====================
const modal = ref(false);
const editing = ref<AssignmentApi.AssignmentDTO | null>(null);
const form = ref({
  allowLate: false,
  deadlineTs: null as null | number,
  description: '',
  maxAttempts: 3,
  title: '',
});

/** 作业说明全文预览（卡片上只显示纯文本摘要） */
const descModal = ref(false);
const descTarget = ref<AssignmentApi.AssignmentDTO | null>(null);

function openDescription(a: AssignmentApi.AssignmentDTO) {
  descTarget.value = a;
  descModal.value = true;
}

// ===================== 发布范围（G2） =====================
const scopeMode = ref<string>('ALL');
const scopeForm = ref<{
  classIds: number[];
  groupIds: number[];
  studentIds: number[];
}>({ classIds: [], groupIds: [], studentIds: [] });
const classOptions = ref<{ label: string; value: number }[]>([]);
const groupOptions = ref<{ label: string; value: number }[]>([]);
const studentOptions = ref<{ label: string; value: number }[]>([]);
const scopeOptionsLoading = ref(false);

/** naive-ui 多选值类型较宽，统一归一为 number[] */
function pickIds(
  key: 'classIds' | 'groupIds' | 'studentIds',
  value: null | number | number[] | string | string[],
) {
  if (Array.isArray(value)) scopeForm.value[key] = value.map(Number);
  else scopeForm.value[key] = value === null ? [] : [Number(value)];
}

function setScopeMode(value: null | number | string) {
  scopeMode.value = value === 'CUSTOM' ? 'CUSTOM' : 'ALL';
}

/** 范围选项来自课程班级、小组与选课名单；单项失败不阻断其余选项 */
async function loadScopeOptions() {
  scopeOptionsLoading.value = true;
  try {
    const [classes, groups, enrollments] = await Promise.all([
      courseApi.listClasses(props.courseId).catch(() => []),
      groupApi.listGroups(props.courseId).catch(() => []),
      courseApi.listEnrollments(props.courseId).catch(() => []),
    ]);
    classOptions.value = (classes ?? []).map((item) => ({
      label: `${item.name}（${item.studentCount} 人）`,
      value: item.id,
    }));
    groupOptions.value = (groups ?? []).map((item) => ({
      label: `${item.name}（${item.memberCount} 人）`,
      value: item.id,
    }));
    studentOptions.value = (enrollments ?? []).map((item) => ({
      label: `${item.nickname || item.username}（${item.username}）`,
      value: item.userId,
    }));
  } finally {
    scopeOptionsLoading.value = false;
  }
}

async function openCreate() {
  editing.value = null;
  form.value = { allowLate: false, deadlineTs: dayjs().add(7, 'day').valueOf(), description: '', maxAttempts: 3, title: '' };
  scopeMode.value = 'ALL';
  scopeForm.value = { classIds: [], groupIds: [], studentIds: [] };
  modal.value = true;
  await loadScopeOptions();
}

async function openEdit(a: AssignmentApi.AssignmentDTO) {
  editing.value = a;
  form.value = {
    allowLate: a.allowLate === 1,
    deadlineTs: a.deadline ? dayjs(a.deadline).valueOf() : null,
    description: a.description ?? '',
    maxAttempts: a.maxAttempts,
    title: a.title,
  };
  modal.value = true;
  await loadScopeOptions();
  await loadTargets(a.id);
}

/** 读取已有范围：无记录即「全部课程」 */
async function loadTargets(assignmentId: number) {
  const targets = (await assignmentApi.listTargets(assignmentId).catch(() => [])) ?? [];
  scopeForm.value = {
    classIds: targets.filter((t) => t.targetType === 'CLASS').map((t) => t.targetId),
    groupIds: targets.filter((t) => t.targetType === 'GROUP').map((t) => t.targetId),
    studentIds: targets.filter((t) => t.targetType === 'STUDENT').map((t) => t.targetId),
  };
  scopeMode.value = targets.length > 0 ? 'CUSTOM' : 'ALL';
}

async function submit() {
  if (!form.value.title.trim()) {
    message.error('请填写作业标题');
    return;
  }
  if (scopeMode.value === 'CUSTOM' && scopeForm.value.classIds.length + scopeForm.value.groupIds.length + scopeForm.value.studentIds.length === 0) {
    message.error('选择「指定范围」时至少填写班级、小组或学生之一');
    return;
  }
  const payload: Partial<AssignmentApi.AssignmentDTO> & { courseId: number } = {
    allowLate: form.value.allowLate ? 1 : 0,
    courseId: props.courseId,
    deadline: form.value.deadlineTs
      ? dayjs(form.value.deadlineTs).format('YYYY-MM-DDTHH:mm:ss')
      : null,
    description: form.value.description,
    maxAttempts: form.value.maxAttempts,
    title: form.value.title.trim(),
  };
  try {
    const saved = editing.value
      ? await assignmentApi.update(editing.value.id, payload)
      : await assignmentApi.create(payload);
    // 范围与作业主体分开保存：作业先落库拿到 id，再覆盖式写入范围（全空=全课程）
    await assignmentApi.saveTargets(saved.id, {
      classIds: scopeMode.value === 'CUSTOM' ? scopeForm.value.classIds : [],
      groupIds: scopeMode.value === 'CUSTOM' ? scopeForm.value.groupIds : [],
      studentIds: scopeMode.value === 'CUSTOM' ? scopeForm.value.studentIds : [],
    });
    message.success(editing.value ? '作业已更新' : '作业已发布');
    modal.value = false;
    await load();
  } catch {
    // 拦截器统一提示
  }
}

function confirmRemove(a: AssignmentApi.AssignmentDTO) {
  dialog.warning({
    title: '删除作业',
    content: `确定删除「${a.title}」？已有提交的作业无法删除（请改用归档）。`,
    positiveText: '删除',
    negativeText: '取消',
    async onPositiveClick() {
      await assignmentApi.remove(a.id);
      message.success('已删除');
      await load();
    },
  });
}

/** 发布 / 下线：status=1 学生可见，status=0 学生列表与提交入口都不可用 */
async function togglePublish(a: AssignmentApi.AssignmentDTO) {
  publishingId.value = a.id;
  try {
    const next = a.status === 1 ? 0 : 1;
    await assignmentApi.update(a.id, { status: next });
    message.success(
      next === 1 ? '已发布，学生可见并可提交' : '已下线，学生不再看到该作业',
    );
    await load();
  } catch {
    // 拦截器统一提示
  } finally {
    publishingId.value = null;
  }
}

// ===================== 提交列表与批改 =====================
const submissionsDrawer = ref(false);
const activeAssignment = ref<AssignmentApi.AssignmentDTO | null>(null);
const submissions = ref<AssignmentApi.SubmissionRow[]>([]);
const submissionsLoading = ref(false);
const retryingSyncId = ref<number | null>(null);
/** 行内编辑的成绩/评语草稿 */
const gradeDraft = ref<Record<number, { comment: string; score: null | number }>>({});

/** 批改抽屉视图：个人提交 / 小组评分（G3） */
const drawerTab = ref<'groups' | 'submissions'>('submissions');
const groupGrades = ref<GroupApi.GroupGradeDTO[]>([]);
const groupGradesLoading = ref(false);
/** 小组统一评分的草稿（按 groupId） */
const groupDrafts = ref<Record<number, { comment: string; score: null | number }>>({});
/** 成员个人评分的草稿（按 submissionId） */
const memberDrafts = ref<Record<number, { comment: string; score: null | number }>>({});
const savingGroupId = ref<null | number>(null);
const savingMemberId = ref<null | number>(null);

/** 只读页面复现（AC-04：独立源沙箱 iframe） */
const previewModal = ref(false);
const previewUrl = ref('');
const previewSandbox = ref('');
const previewRow = ref<AssignmentApi.SubmissionRow | null>(null);
/** 复现弹窗：全屏开关 + 刷新计数（iframe 重建） */
const previewFullscreen = ref(false);
const previewReloadKey = ref(0);

/** 版本对比（同一作业两次提交，FR-05-06） */
const diffModal = ref(false);
const diffA = ref<SnapshotApi.SnapshotDTO | null>(null);
const diffB = ref<SnapshotApi.SnapshotDTO | null>(null);

/** 附件（V1.3）：各提交的附件数量 + 预览弹窗 */
const attachmentCounts = ref<Record<number, number>>({});
const attachmentVisible = ref(false);
const attachmentItems = ref<AttachmentApi.Attachment[]>([]);
const attachmentTitle = ref('附件预览');

async function openAttachments(row: AssignmentApi.SubmissionRow) {
  attachmentTitle.value = `${row.nickname || row.username} · 第 ${row.attemptNo} 次提交附件`;
  attachmentItems.value = (await attachmentApi.listBySubmission(row.id)) ?? [];
  attachmentVisible.value = true;
}

const giteaModal = ref(false);
const giteaAssignment = ref<AssignmentApi.AssignmentDTO | null>(null);
const giteaInitialBranch = ref('');

const submissionGroups = computed(() => {
  const groups = new Map<number, AssignmentApi.SubmissionRow[]>();
  for (const row of submissions.value) {
    const rows = groups.get(row.studentId) ?? [];
    rows.push(row);
    groups.set(row.studentId, rows);
  }
  return [...groups.entries()].sort(([left], [right]) => left - right);
});

function openGitea(a: AssignmentApi.AssignmentDTO, branch = '') {
  giteaAssignment.value = a;
  giteaInitialBranch.value = branch;
  giteaModal.value = true;
}

function openStudentGitea(studentId: number) {
  if (!activeAssignment.value) return;
  openGitea(activeAssignment.value, `a${activeAssignment.value.id}-u${studentId}`);
}

async function openSubmissions(a: AssignmentApi.AssignmentDTO) {
  activeAssignment.value = a;
  submissionsDrawer.value = true;
  drawerTab.value = 'submissions';
  await Promise.all([loadSubmissions(a.id), loadGroupGrades(a.id)]);
}

async function loadGroupGrades(assignmentId: number) {
  groupGradesLoading.value = true;
  try {
    groupGrades.value = (await groupApi.listGroupGrades(assignmentId)) ?? [];
    groupDrafts.value = {};
    memberDrafts.value = {};
    for (const row of groupGrades.value) {
      groupDrafts.value[row.groupId] = {
        comment: row.comment ?? '',
        score: row.score,
      };
      for (const member of row.members) {
        if (member.submissionId) {
          memberDrafts.value[member.submissionId] = {
            comment: '',
            score: member.score,
          };
        }
      }
    }
  } catch {
    groupGrades.value = [];
  } finally {
    groupGradesLoading.value = false;
  }
}

/** 小组统一评分：组内已提交成员同分，个人评分成员保持原分 */
async function saveGroupScore(row: GroupApi.GroupGradeDTO) {
  const draft = groupDrafts.value[row.groupId];
  if (!draft || draft.score === null || draft.score === undefined) {
    message.warning('请先填写小组分（0-100）');
    return;
  }
  savingGroupId.value = row.groupId;
  try {
    await groupApi.saveGroupGrade(activeAssignment.value!.id, row.groupId, {
      comment: draft.comment || undefined,
      score: draft.score,
    });
    message.success(`已登记 ${row.groupName} 小组分 ${draft.score}`);
    await Promise.all([
      loadGroupGrades(activeAssignment.value!.id),
      loadSubmissions(activeAssignment.value!.id),
    ]);
  } catch {
    // 拦截器统一提示
  } finally {
    savingGroupId.value = null;
  }
}

/** 小组分与评语草稿写入 */
function updateGroupScore(row: GroupApi.GroupGradeDTO, value: null | number) {
  const draft = groupDrafts.value[row.groupId];
  if (draft) draft.score = value;
}

function updateGroupComment(row: GroupApi.GroupGradeDTO, value: string) {
  const draft = groupDrafts.value[row.groupId];
  if (draft) draft.comment = value;
}

function updateMemberScore(
  member: GroupApi.GroupGradeMemberDTO,
  value: null | number,
) {
  if (!member.submissionId) return;
  const draft = memberDrafts.value[member.submissionId];
  if (draft) draft.score = value;
}

/** 组内个人单独评分：覆盖小组分（score_source=INDIVIDUAL） */
async function saveMemberScore(member: GroupApi.GroupGradeMemberDTO) {
  if (!member.submissionId) return;
  const draft = memberDrafts.value[member.submissionId];
  if (!draft || draft.score === null || draft.score === undefined) {
    message.warning('请先填写分数（0-100）');
    return;
  }
  savingMemberId.value = member.submissionId;
  try {
    await assignmentApi.grade(member.submissionId, {
      comment: draft.comment || null,
      score: draft.score,
    });
    message.success(`已单独评分：${member.nickname || member.username} ${draft.score}`);
    await Promise.all([
      loadGroupGrades(activeAssignment.value!.id),
      loadSubmissions(activeAssignment.value!.id),
    ]);
  } catch {
    // 拦截器统一提示
  } finally {
    savingMemberId.value = null;
  }
}

async function loadSubmissions(assignmentId: number) {
  submissionsLoading.value = true;
  try {
    submissions.value = (await assignmentApi.listSubmissions(assignmentId)) ?? [];
    gradeDraft.value = {};
    for (const row of submissions.value) {
      gradeDraft.value[row.id] = { comment: row.comment ?? '', score: row.score };
    }
    await loadAttachmentCounts(assignmentId);
  } finally {
    submissionsLoading.value = false;
  }
}

/** 附件数量一次查全，避免逐行请求；失败不影响批改主流程 */
async function loadAttachmentCounts(assignmentId: number) {
  try {
    const rows = (await attachmentApi.counts(assignmentId)) ?? [];
    const map: Record<number, number> = {};
    for (const row of rows) map[row.submissionId] = row.attachmentCount;
    attachmentCounts.value = map;
  } catch {
    attachmentCounts.value = {};
  }
}

async function saveGrade(row: AssignmentApi.SubmissionRow) {
  const draft = gradeDraft.value[row.id];
  if (!draft) return;
  try {
    await assignmentApi.grade(row.id, { comment: draft.comment || null, score: draft.score });
    message.success(`已登记成绩：${row.username} 第 ${row.attemptNo} 次提交`);
    await loadSubmissions(row.assignmentId);
  } catch {
    // 拦截器统一提示
  }
}

async function retrySync(row: AssignmentApi.SubmissionRow) {
  retryingSyncId.value = row.id;
  try {
    const updated = await assignmentApi.retrySync(row.id);
    if (updated.syncStatus === 'SYNCED') message.success('同步重试成功');
    else message.error('同步重试失败，请查看原因');
    await loadSubmissions(row.assignmentId);
  } catch {
    // 拦截器统一提示
  } finally {
    retryingSyncId.value = null;
  }
}

function updateGradeScore(row: AssignmentApi.SubmissionRow, value: null | number) {
  const draft = gradeDraft.value[row.id];
  if (draft) draft.score = value;
}

function updateGradeComment(row: AssignmentApi.SubmissionRow, value: string) {
  const draft = gradeDraft.value[row.id];
  if (draft) draft.comment = value;
}

async function openReproduce(row: AssignmentApi.SubmissionRow) {
  const info = await assignmentApi.previewUrl(row.id);
  previewRow.value = row;
  previewUrl.value = info.url;
  previewSandbox.value = info.sandbox;
  previewFullscreen.value = false;
  previewReloadKey.value += 1;
  previewModal.value = true;
}

/** 选择同一学生的两次提交做版本对比（FR-05-06） */
const comparePick = ref<AssignmentApi.SubmissionRow | null>(null);
function pickCompare(row: AssignmentApi.SubmissionRow) {
  if (!comparePick.value) {
    comparePick.value = row;
    message.info(`已选基准：${row.username} 第 ${row.attemptNo} 次，再选择另一份提交完成对比`);
    return;
  }
  if (comparePick.value.id === row.id) {
    comparePick.value = null;
    return;
  }
  if (comparePick.value.studentId !== row.studentId) {
    message.error('版本对比需选择同一学生的两次提交');
    comparePick.value = null;
    return;
  }
  // 构造最小 SnapshotDTO 复用 diff 组件
  diffA.value = {
    archiveFailReason: null,
    archiveStatus: 'DONE',
    createdAt: comparePick.value.submittedAt,
    fileCount: comparePick.value.fileCount,
    gitCommit: comparePick.value.gitCommit,
    id: comparePick.value.snapshotId,
    label: `${comparePick.value.username} 第${comparePick.value.attemptNo}次`,
    sizeBytes: comparePick.value.sizeBytes,
    storageKey: null,
    type: 'SUBMIT',
    workspaceId: 0,
  };
  diffB.value = {
    archiveFailReason: null,
    archiveStatus: 'DONE',
    createdAt: row.submittedAt,
    fileCount: row.fileCount,
    gitCommit: row.gitCommit,
    id: row.snapshotId,
    label: `${row.username} 第${row.attemptNo}次`,
    sizeBytes: row.sizeBytes,
    storageKey: null,
    type: 'SUBMIT',
    workspaceId: 0,
  };
  diffModal.value = true;
}

function onDiffClose() {
  diffModal.value = false;
  comparePick.value = null;
}

onMounted(load);
</script>

<template>
  <div>
    <div class="mb-3 flex flex-wrap items-center justify-between gap-2">
      <div class="flex items-baseline gap-2">
        <span class="text-sm font-medium">作业</span>
        <span class="text-xs text-gray-400">
          共 {{ assignments.length }} 个 · 已发布 {{ publishedCount }} 个
        </span>
      </div>
      <NButton size="small" type="primary" @click="openCreate">新增作业</NButton>
    </div>

    <div
      v-if="assignments.length === 0"
      class="rounded border border-dashed border-gray-300 px-4 py-6 text-center text-xs text-gray-400 dark:border-gray-700"
    >
      暂无作业，点击「新增作业」创建；新建后默认已发布，可随时下线
    </div>

    <div class="space-y-3">
      <div
        v-for="a in assignments"
        :key="a.id"
        class="overflow-hidden rounded-lg border border-gray-200 bg-white transition-shadow hover:shadow-sm dark:border-gray-700 dark:bg-transparent"
      >
        <div class="flex flex-col gap-3 p-4 lg:flex-row lg:items-start lg:justify-between">
          <div class="min-w-0 flex-1">
            <div class="mb-1 flex flex-wrap items-center gap-2">
              <span class="text-sm font-semibold">{{ a.title }}</span>
              <NTag
                size="small"
                :bordered="false"
                :type="a.status === 1 ? 'success' : 'warning'"
              >
                {{ a.status === 1 ? '已发布' : '未发布' }}
              </NTag>
              <NTag
                v-if="a.scopeLabel && a.scopeLabel !== '全部课程'"
                size="small"
                :bordered="false"
                type="info"
              >
                {{ a.scopeLabel }}
              </NTag>
              <NTag v-if="a.allowLate === 1" size="small" :bordered="false">允许迟交</NTag>
            </div>
            <p class="mb-1 line-clamp-2 text-xs text-gray-500">
              {{ markdownExcerpt(a.description) || '（无作业说明）' }}
            </p>
            <NButton
              v-if="a.description"
              size="tiny"
              text
              type="primary"
              class="mb-2"
              @click="openDescription(a)"
            >
              查看说明
            </NButton>
            <div class="flex flex-wrap items-center gap-x-4 gap-y-1 text-xs text-gray-500">
              <span>
                截止：{{ a.deadline ? dayjs(a.deadline).format('YYYY-MM-DD HH:mm') : '不限' }}
              </span>
              <span>最多 {{ a.maxAttempts }} 次提交</span>
              <span>范围：{{ a.scopeLabel ?? '全部课程' }}</span>
              <span>{{ a.status === 1 ? '学生可见' : '学生不可见' }}</span>
            </div>
          </div>
          <div class="flex shrink-0 flex-wrap items-center gap-1 lg:justify-end">
            <IconButton
              :icon="ListIcon"
              tooltip="提交列表与批改"
              type="primary"
              @click="openSubmissions(a)"
            />
            <IconButton
              :icon="a.status === 1 ? UnlinkIcon : RocketIcon"
              :tooltip="a.status === 1 ? '下线' : '发布'"
              :type="a.status === 1 ? 'warning' : 'success'"
              :loading="publishingId === a.id"
              @click="togglePublish(a)"
            />
            <IconButton :icon="EditIcon" tooltip="编辑作业" @click="openEdit(a)" />
            <IconButton
              :icon="ExportIcon"
              tooltip="导出归档"
              :href="assignmentApi.assignmentArchiveUrl(a.id)"
            />
            <IconButton :icon="GitBranchIcon" tooltip="Gitea 仓库" @click="openGitea(a)" />
            <NPopconfirm @positive-click="confirmRemove(a)">
              <template #trigger>
                <IconButton :icon="DeleteIcon" tooltip="删除作业" type="error" />
              </template>
              确认删除该作业？
            </NPopconfirm>
          </div>
        </div>
      </div>
    </div>

    <!-- 作业创建/编辑 -->
    <NModal
      v-model:show="modal"
      preset="card"
      :title="editing ? '编辑作业' : '新增作业'"
      style="width: min(1040px, 94vw)"
    >
      <div class="asm-form">
        <section class="asm-block">
          <div class="asm-block-title">基本信息</div>
          <div class="asm-field">
            <label class="asm-label">
              作业标题
              <span class="asm-required">*</span>
            </label>
            <NInput
              v-model:value="form.title"
              placeholder="如 实验一：Vue 计数器"
              maxlength="120"
              show-count
            />
          </div>
          <div class="asm-grid">
            <div class="asm-field">
              <label class="asm-label">截止时间</label>
              <NDatePicker
                v-model:value="form.deadlineTs"
                type="datetime"
                clearable
                class="w-full"
              />
            </div>
            <div class="asm-field">
              <label class="asm-label">提交次数</label>
              <NInputNumber
                v-model:value="form.maxAttempts"
                :min="1"
                :max="20"
                class="w-full"
              />
            </div>
            <div class="asm-field">
              <label class="asm-label">允许迟交</label>
              <div class="asm-switch">
                <NSwitch v-model:value="form.allowLate" />
                <span class="asm-hint">
                  {{ form.allowLate ? '截止后仍可提交' : '截止后不可提交' }}
                </span>
              </div>
            </div>
          </div>
        </section>

        <section class="asm-block">
          <div class="asm-block-title">
            作业说明
            <span class="asm-block-sub">支持 Markdown 与图片，左侧编辑、右侧实时预览</span>
          </div>
          <MarkdownEditor v-model="form.description" :rows="12" />
        </section>

        <section class="asm-block">
          <div class="asm-block-title">发布范围</div>
          <NRadioGroup :value="scopeMode" class="mb-2" @update:value="setScopeMode">
            <NRadioButton value="ALL">全部课程</NRadioButton>
            <NRadioButton value="CUSTOM">指定范围</NRadioButton>
          </NRadioGroup>
          <div v-if="scopeMode === 'CUSTOM'" class="space-y-2">
            <NSelect
              :value="scopeForm.classIds"
              :options="classOptions"
              :loading="scopeOptionsLoading"
              multiple
              filterable
              clearable
              placeholder="按班级发布（可多选）"
              @update:value="(v) => pickIds('classIds', v)"
            />
            <NSelect
              :value="scopeForm.groupIds"
              :options="groupOptions"
              :loading="scopeOptionsLoading"
              multiple
              filterable
              clearable
              placeholder="按小组发布（可多选，组内成员可见）"
              @update:value="(v) => pickIds('groupIds', v)"
            />
            <NSelect
              :value="scopeForm.studentIds"
              :options="studentOptions"
              :loading="scopeOptionsLoading"
              multiple
              filterable
              clearable
              placeholder="指定学生（可多选）"
              @update:value="(v) => pickIds('studentIds', v)"
            />
            <div class="text-xs text-gray-400">
              三类范围命中任一即可见；范围外的学生在作业列表看不到该作业，也无法提交。
              小组只用于发布与评分，不共享工作区。
            </div>
          </div>
          <div v-else class="text-xs text-gray-400">
            课程内全部学生可见（存量作业默认口径）。
          </div>
        </section>
      </div>

      <template #footer>
        <div class="flex items-center justify-between gap-2">
          <span class="text-xs text-gray-400">
            {{ editing ? '保存后学生端说明同步更新' : '新建后默认已发布，可随时下线' }}
          </span>
          <div class="flex gap-2">
            <NButton @click="modal = false">取消</NButton>
            <NButton type="primary" @click="submit">保存</NButton>
          </div>
        </div>
      </template>
    </NModal>

    <!-- 作业说明全文预览 -->
    <NModal
      v-model:show="descModal"
      preset="card"
      :title="descTarget?.title ? `作业说明 · ${descTarget.title}` : '作业说明'"
      style="width: min(760px, 92vw)"
    >
      <MarkdownView :content="descTarget?.description" empty-text="（无作业说明）" />
    </NModal>

    <!-- 提交列表与批改（FR-05-05） -->
    <NDrawer v-model:show="submissionsDrawer" :width="880" placement="right">
      <NDrawerContent :title="`提交列表 · ${activeAssignment?.title ?? ''}`" closable>
        <NTabs v-model:value="drawerTab" type="line" animated>
          <NTabPane name="submissions" :tab="`个人提交（${submissions.length}）`">
        <div
          v-for="[studentId, rows] in submissionGroups"
          :key="studentId"
          class="mb-3 rounded-lg border border-gray-200 p-3 text-sm dark:border-gray-700"
        >
          <div class="mb-2 flex flex-wrap items-center gap-2 border-b border-gray-100 pb-2 dark:border-gray-800">
            <span class="font-medium">{{ rows[0]?.nickname || rows[0]?.username }}</span>
            <span class="text-xs text-gray-400">{{ rows[0]?.username }}</span>
            <NTag size="small" :bordered="false" type="info">学生 ID {{ studentId }}</NTag>
            <NTag size="small" :bordered="false">Gitea 用户名 {{ studentId }}</NTag>
            <IconButton
              size="tiny"
              :icon="GitBranchIcon"
              tooltip="查看分支代码"
              @click="openStudentGitea(studentId)"
            />
          </div>
          <div v-for="row in rows" :key="row.id" class="mb-3 last:mb-0">
            <div class="mb-1 flex flex-wrap items-center gap-2">
              <NTag size="small" :bordered="false">第 {{ row.attemptNo }} 次</NTag>
              <NTag
                size="small"
                :bordered="false"
                :type="row.status === 'LATE' ? 'warning' : 'success'"
              >
                {{ row.status === 'LATE' ? '迟交' : '按时' }}
              </NTag>
              <NTag
                size="small"
                :bordered="false"
                :type="row.syncStatus === 'FAILED' ? 'error' : row.syncStatus === 'SYNCED' ? 'success' : 'warning'"
              >
                {{ row.syncStatus === 'FAILED' ? '同步失败' : row.syncStatus === 'SYNCED' ? '已同步' : '待同步' }}
              </NTag>
              <span class="font-mono text-xs text-gray-400">{{ row.gitCommit?.slice(0, 8) }}</span>
              <span class="text-xs text-gray-400">
                {{ dayjs(row.submittedAt).format('MM-DD HH:mm') }} · {{ row.fileCount }} 文件
              </span>
            </div>
            <div v-if="row.lateReason" class="mb-1 text-xs text-orange-500">
              迟交原因：{{ row.lateReason }}
            </div>
            <div v-if="row.syncFailReason" class="mb-1 text-xs text-red-500">
              同步失败原因：{{ row.syncFailReason }}
            </div>
            <div class="flex flex-wrap items-center gap-2">
              <IconButton
                v-if="row.syncStatus === 'FAILED'"
                size="tiny"
                :icon="RefreshIcon"
                tooltip="重试同步"
                type="warning"
                :loading="retryingSyncId === row.id"
                @click="retrySync(row)"
              />
              <NInputNumber
                :value="gradeDraft[row.id]?.score ?? null"
                size="small"
                class="!w-24"
                :max="100"
                :min="0"
                placeholder="成绩"
                @update:value="(value: null | number) => updateGradeScore(row, value)"
              />
              <NInput
                :value="gradeDraft[row.id]?.comment ?? ''"
                size="small"
                class="!w-64"
                placeholder="评语"
                @update:value="(value: string) => updateGradeComment(row, value)"
              />
              <IconButton
                size="tiny"
                :icon="SaveIcon"
                tooltip="保存成绩"
                type="primary"
                @click="saveGrade(row)"
              />
              <IconButton
                size="tiny"
                :icon="EyeIcon"
                tooltip="页面复现"
                @click="openReproduce(row)"
              />
              <IconButton
                size="tiny"
                :icon="PaperclipIcon"
                :tooltip="`附件${attachmentCounts[row.id] ? `（${attachmentCounts[row.id]}）` : ''}`"
                :type="attachmentCounts[row.id] ? 'info' : 'default'"
                @click="openAttachments(row)"
              />
              <IconButton
                size="tiny"
                :icon="DownloadIcon"
                tooltip="下载归档"
                :href="assignmentApi.archiveUrl(row.id)"
              />
              <IconButton
                size="tiny"
                :icon="CompareIcon"
                :tooltip="comparePick?.id === row.id ? '取消对比基准' : '设为对比基准'"
                :type="comparePick?.id === row.id ? 'warning' : 'default'"
                @click="pickCompare(row)"
              />
              <NTag
                v-if="row.score !== null && row.score !== undefined"
                size="small"
                :bordered="false"
                type="primary"
              >
                已评分 {{ row.score }}
              </NTag>
            </div>
          </div>
        </div>
        <div
          v-if="submissions.length === 0 && !submissionsLoading"
          class="py-10 text-center text-xs text-gray-400"
        >
          暂无提交记录
        </div>
          </NTabPane>

          <NTabPane name="groups" :tab="`小组评分（${groupGrades.length}）`">
            <div class="mb-2 text-xs text-gray-400">
              小组分只作用于组内已提交成员：评分后组内已提交成员同分，未提交成员不得分；已做个人评分的成员保持个人分，不被小组分覆盖。
            </div>
            <div
              v-if="groupGrades.length === 0 && !groupGradesLoading"
              class="py-10 text-center text-xs text-gray-400"
            >
              该课程暂无小组，请先到「学生分组」页建组
            </div>
            <div
              v-for="row in groupGrades"
              :key="row.groupId"
              class="mb-3 rounded-lg border border-gray-200 p-3 text-sm dark:border-gray-700"
            >
              <div
                class="mb-2 flex flex-wrap items-center gap-2 border-b border-gray-100 pb-2 dark:border-gray-800"
              >
                <span class="font-medium">{{ row.groupName }}</span>
                <NTag size="small" :bordered="false" type="info">
                  已提交 {{ row.submittedCount }}/{{ row.memberCount }}
                </NTag>
                <NTag
                  v-if="row.score !== null && row.score !== undefined"
                  size="small"
                  :bordered="false"
                  type="primary"
                >
                  当前小组分 {{ row.score }}
                </NTag>
                <NTag v-else size="small" :bordered="false">未评分</NTag>
                <span v-if="row.gradedAt" class="text-xs text-gray-400">
                  {{ dayjs(row.gradedAt).format('MM-DD HH:mm') }} 评分
                </span>
              </div>
              <div class="mb-3 flex flex-wrap items-center gap-2">
                <NInputNumber
                  :value="groupDrafts[row.groupId]?.score ?? null"
                  size="small"
                  class="!w-24"
                  :max="100"
                  :min="0"
                  placeholder="小组分"
                  @update:value="(value: null | number) => updateGroupScore(row, value)"
                />
                <NInput
                  :value="groupDrafts[row.groupId]?.comment ?? ''"
                  size="small"
                  class="!w-64"
                  placeholder="小组评语"
                  @update:value="(value: string) => updateGroupComment(row, value)"
                />
                <NButton
                  size="tiny"
                  type="primary"
                  :loading="savingGroupId === row.groupId"
                  @click="saveGroupScore(row)"
                >
                  保存小组分
                </NButton>
              </div>
              <div
                v-for="member in row.members"
                :key="member.userId"
                class="mb-2 flex flex-wrap items-center gap-2 last:mb-0"
              >
                <span class="min-w-24 font-medium">
                  {{ member.nickname || member.username }}
                </span>
                <span class="text-xs text-gray-400">{{ member.username }}</span>
                <NTag
                  v-if="!member.submissionId"
                  size="small"
                  :bordered="false"
                  type="warning"
                >
                  未提交 · 不得分
                </NTag>
                <template v-else>
                  <NTag
                    v-if="member.scoreSource === 'INDIVIDUAL'"
                    size="small"
                    :bordered="false"
                    type="success"
                  >
                    个人评分 {{ member.score ?? '-' }}
                  </NTag>
                  <NTag
                    v-else-if="member.scoreSource === 'GROUP'"
                    size="small"
                    :bordered="false"
                    type="info"
                  >
                    小组分 {{ member.score ?? '-' }}
                  </NTag>
                  <NTag v-else size="small" :bordered="false">未评分</NTag>
                  <NInputNumber
                    :value="memberDrafts[member.submissionId]?.score ?? null"
                    size="tiny"
                    class="!w-20"
                    :max="100"
                    :min="0"
                    placeholder="分数"
                    @update:value="(value: null | number) => updateMemberScore(member, value)"
                  />
                  <NButton
                    size="tiny"
                    :loading="savingMemberId === member.submissionId"
                    @click="saveMemberScore(member)"
                  >
                    单独评分
                  </NButton>
                </template>
              </div>
            </div>
          </NTabPane>
        </NTabs>
      </NDrawerContent>
    </NDrawer>

    <!-- 只读页面复现（AC-04：独立源沙箱）—— 近全屏布局，便于查看整页效果 -->
    <NModal
      v-model:show="previewModal"
      preset="card"
      :title="`页面复现 · ${previewRow?.username ?? ''} 第 ${previewRow?.attemptNo ?? ''} 次提交`"
      :style="
        previewFullscreen
          ? { width: '100vw', height: '100vh', maxWidth: '100vw', margin: '0' }
          : { width: '96vw', maxWidth: '96vw', height: '94vh' }
      "
    >
      <div class="mb-2 flex flex-wrap items-center justify-between gap-2">
        <div class="text-xs text-gray-500">
          沙箱隔离只读预览，可直接操作页面验证效果
        </div>
        <div class="flex items-center gap-2">
          <NButton size="tiny" @click="previewReloadKey += 1">刷新</NButton>
          <NButton
            size="tiny"
            tag="a"
            :href="previewUrl"
            target="_blank"
            rel="noopener noreferrer"
          >
            新窗口打开
          </NButton>
          <NButton
            size="tiny"
            type="primary"
            ghost
            @click="previewFullscreen = !previewFullscreen"
          >
            {{ previewFullscreen ? '退出全屏' : '全屏' }}
          </NButton>
        </div>
      </div>
      <iframe
        v-if="previewModal && previewUrl"
        :key="previewReloadKey"
        :src="previewUrl"
        :sandbox="previewSandbox || 'allow-scripts allow-forms allow-modals allow-popups'"
        referrerpolicy="no-referrer"
        class="w-full rounded border border-gray-200 bg-white dark:border-gray-700"
        :style="{
          height: previewFullscreen
            ? 'calc(100vh - 140px)'
            : 'calc(94vh - 140px)',
        }"
        title="提交版本页面复现"
      />
    </NModal>

    <!-- 提交附件预览（V1.3：docx/pdf/图片/md/txt 浏览器内直接看） -->
    <AttachmentPreview
      v-model:show="attachmentVisible"
      :items="attachmentItems"
      :title="attachmentTitle"
    />

    <!-- 提交版本对比（FR-05-06） -->
    <SnapshotDiffModal
      v-model:show="diffModal"
      :snapshot-a="diffA"
      :snapshot-b="diffB"
      @closed="onDiffClose"
    />
    <GiteaBranchBrowser
      v-model:show="giteaModal"
      :assignment-id="giteaAssignment?.id ?? 0"
      :initial-branch="giteaInitialBranch"
      :title="giteaAssignment?.title ?? ''"
    />
  </div>
</template>

<style scoped>
/* 新增/编辑作业弹窗：分块 + 三列栅格，替代原先单列左标签表单 */
.asm-form {
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.asm-block {
  padding: 14px 16px;
  border: 1px solid hsl(var(--codify-border));
  border-radius: 12px;
  background: hsl(var(--codify-surface-muted) / 0.5);
}

.asm-block-title {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  gap: 8px;
  margin-bottom: 12px;
  color: hsl(var(--codify-foreground));
  font-size: 14px;
  font-weight: 650;
}

.asm-block-title::before {
  width: 3px;
  height: 13px;
  border-radius: 2px;
  background: hsl(var(--codify-primary));
  content: '';
  transform: translateY(1px);
}

.asm-block-sub {
  color: hsl(var(--codify-muted));
  font-size: 12px;
  font-weight: 400;
}

.asm-field {
  display: flex;
  flex-direction: column;
  gap: 6px;
  min-width: 0;
}

.asm-field + .asm-field {
  margin-top: 0;
}

.asm-label {
  color: hsl(var(--codify-muted));
  font-size: 12.5px;
  font-weight: 500;
}

.asm-required {
  margin-left: 2px;
  color: hsl(var(--codify-warning));
}

.asm-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.4fr) minmax(0, 1fr) minmax(0, 1fr);
  gap: 14px;
  margin-top: 14px;
}

@media (max-width: 760px) {
  .asm-grid {
    grid-template-columns: minmax(0, 1fr);
  }
}

.asm-switch {
  display: flex;
  align-items: center;
  gap: 8px;
  height: 34px;
}

.asm-hint {
  color: hsl(var(--codify-muted));
  font-size: 12px;
}
</style>

