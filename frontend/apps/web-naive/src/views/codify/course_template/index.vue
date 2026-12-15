<script setup lang="ts">
/**
 * 案例模板管理（课程 / 作业 / 练习，任课教师/超管维护）。
 *
 * 顶部选择对象类型与对象：COURSE 走 courseTemplateApi，ASSIGNMENT/QUESTION 走
 * taskTemplateApi；两者 DTO 字段同名，经统一 adapter 复用同一套浏览/编辑逻辑。
 * 目录名 course_template 与后端菜单 component 保持一致，不要改名。
 */
defineOptions({ name: 'CourseTemplatePage' });

import {
  computed,
  defineComponent,
  h,
  markRaw,
  nextTick,
  onBeforeUnmount,
  onMounted,
  ref,
  watch,
  type PropType,
  type VNode,
} from 'vue';
import { useRoute } from 'vue-router';

import {
  NButton,
  NCard,
  NCheckbox,
  NEmpty,
  NIcon,
  NPopconfirm,
  NSelect,
  NSpace,
  NSpin,
  NSwitch,
  NTag,
  NUpload,
  useDialog,
  useMessage,
  type UploadCustomRequestOptions,
} from 'naive-ui';

import { useAccessStore } from '@vben/stores';

import { assignmentApi, type AssignmentApi } from '#/api/codify/assignment';
import { courseTemplateApi } from '#/api/codify/course-template';
import {
  taskTemplateApi,
  type TaskTemplateApi,
} from '#/api/codify/task-template';
import {
  languageForFileName,
  monaco,
  setupMonaco,
  type Monaco,
} from '#/codify/editor/monaco';
import { useCourseStore } from '#/store';
import {
  AddIcon,
  DeleteIcon,
  DownloadIcon,
  FileIcon,
  SaveIcon,
} from '../icons';

const route = useRoute();
const message = useMessage();
const dialog = useDialog();

// ===================== 状态 =====================
type TemplateOwnerType = 'ASSIGNMENT' | 'COURSE' | 'QUESTION';

/** 课程模板与活动模板 DTO 的公共结构（字段同名，仅入口键不同） */
interface TemplateFileDTO {
  binary: boolean;
  id: number;
  path: string;
  sizeBytes: number;
  updatedAt: string;
}
interface TemplateDTO {
  /** COURSE 模板无此字段（视为已配置）；ASSIGNMENT/QUESTION 由后端返回 */
  configured?: boolean;
  entryPath: string;
  fileCount: number;
  files: TemplateFileDTO[];
  id?: number;
  status: number;
  totalBytes: number;
  updatedAt: null | string;
}
interface TemplateFileContentDTO {
  binary: boolean;
  content: null | string;
  fileId: number;
  path: string;
}
interface TemplateUpdateRequest {
  entryPath?: string;
  status?: number;
}

/** 统一 API 适配器：屏蔽课程模板 / 活动模板两套后端接口 */
interface TemplateAdapter {
  deleteFile(fileId: number): Promise<void>;
  downloadUrl(fileId: number): string;
  get(): Promise<TemplateDTO>;
  importArchive(file: File, overwrite: boolean): Promise<void>;
  readFile(fileId: number): Promise<TemplateFileContentDTO>;
  remove(): Promise<void>;
  saveFile(fileId: number, content: string): Promise<void>;
  update(data: TemplateUpdateRequest): Promise<void>;
  uploadFiles(files: File[], overwrite: boolean): Promise<void>;
}

const ownerType = ref<TemplateOwnerType>('COURSE');

// 课程由框架顶栏的全局选择器提供，本页只读取当前课程
const courseStore = useCourseStore();
const selectedCourseId = computed(() => courseStore.currentCourseId);

const assignments = ref<AssignmentApi.AssignmentWithCount[]>([]);
const assignmentsLoading = ref(false);
const selectedAssignmentId = ref<number | null>(null);

const questions = ref<TaskTemplateApi.QuestionOptionDTO[]>([]);
const questionsLoading = ref(false);
const selectedQuestionId = ref<number | null>(null);

const detail = ref<TemplateDTO | null>(null);
const detailLoading = ref(false);
const entryPathDraft = ref('');
const overwrite = ref(false);
/** 多标签页：files 模板文件与编辑 / upload 上传与导入 */
const activeTab = ref<'files' | 'upload'>('files');

const activeFileId = ref<number | null>(null);
const activeFilePath = ref('');
const fileLoading = ref(false);
const saving = ref(false);
const dirty = ref(false);

/** 二进制图片预览的 object URL 与加载状态 */
const previewUrl = ref('');
const imageError = ref(false);
let previewObjectUrl: string | null = null;
/** 递增令牌：切换文件时让进行中的预览请求失效，避免竞态写回旧预览 */
let previewRequestToken = 0;

const uploadLoading = ref(false);
const archiveLoading = ref(false);
const archiveInput = ref<HTMLInputElement | null>(null);

const assignmentOptions = computed(() =>
  assignments.value.map((assignment) => ({
    label: assignment.title,
    value: assignment.id,
  })),
);
const questionOptions = computed(() =>
  questions.value.map((question) => ({
    label: question.name || question.title,
    value: question.id,
  })),
);

/** 当前选中对象的 id：COURSE=课程 / ASSIGNMENT=作业 / QUESTION=题目 */
const currentTargetId = computed(() => {
  if (ownerType.value === 'COURSE') return selectedCourseId.value;
  if (ownerType.value === 'ASSIGNMENT') return selectedAssignmentId.value;
  return selectedQuestionId.value;
});
/** 任一选择变化时重新加载模板详情 */
const ownerKey = computed(() =>
  currentTargetId.value ? `${ownerType.value}:${currentTargetId.value}` : '',
);

/** 课程标签页只读展示顶栏全局选中的课程（课程选择统一收归框架顶栏） */
const currentCourseName = computed(() => {
  const course = courseStore.currentCourse;
  return course ? `${course.name}（${course.code}）` : '';
});

/** 未选中关联对象 / 详情不可用时的空状态引导文案 */
const emptyHint = computed(() => {
  if (!currentTargetId.value) {
    if (ownerType.value === 'COURSE') {
      return '请先在页面顶部的全局课程选择器中选择课程';
    }
    if (ownerType.value === 'ASSIGNMENT') {
      return selectedCourseId.value
        ? '请选择作业以管理其模板'
        : '请先在页面顶部的全局课程选择器中选择课程';
    }
    return '请选择练习题目以管理其模板';
  }
  return '模板详情加载失败，或当前账号无该对象的管理权限';
});

/** 按当前对象类型返回对应后端实现 */
const api = computed<TemplateAdapter>(() => {
  if (ownerType.value === 'COURSE') {
    const courseId = selectedCourseId.value ?? 0;
    return {
      deleteFile: (fileId) => courseTemplateApi.deleteFile(courseId, fileId),
      downloadUrl: (fileId) => courseTemplateApi.downloadUrl(courseId, fileId),
      get: () => courseTemplateApi.get(courseId),
      importArchive: (file, overwriteFiles) =>
        courseTemplateApi.importArchive(courseId, file, overwriteFiles),
      readFile: (fileId) => courseTemplateApi.readFile(courseId, fileId),
      remove: () => courseTemplateApi.remove(courseId),
      saveFile: (fileId, content) =>
        courseTemplateApi.saveFile(courseId, fileId, content),
      update: (data) => courseTemplateApi.update(courseId, data),
      uploadFiles: (files, overwriteFiles) =>
        courseTemplateApi.uploadFiles(courseId, files, overwriteFiles),
    };
  }
  const type = ownerType.value as TaskTemplateApi.OwnerType;
  const ownerId = currentTargetId.value ?? 0;
  return {
    deleteFile: (fileId) => taskTemplateApi.deleteFile(type, ownerId, fileId),
    downloadUrl: (fileId) => taskTemplateApi.downloadUrl(type, ownerId, fileId),
    get: () => taskTemplateApi.get(type, ownerId),
    importArchive: (file, overwriteFiles) =>
      taskTemplateApi.importArchive(type, ownerId, file, overwriteFiles),
    readFile: (fileId) => taskTemplateApi.readFile(type, ownerId, fileId),
    remove: () => taskTemplateApi.remove(type, ownerId),
    saveFile: (fileId, content) =>
      taskTemplateApi.saveFile(type, ownerId, fileId, content),
    update: (data) => taskTemplateApi.update(type, ownerId, data),
    uploadFiles: (files, overwriteFiles) =>
      taskTemplateApi.uploadFiles(type, ownerId, files, overwriteFiles),
  };
});

const activeFile = computed(
  () =>
    detail.value?.files?.find((file) => file.id === activeFileId.value) ?? null,
);

const entryPathOptions = computed(() =>
  (detail.value?.files ?? [])
    .filter((file) => !file.binary)
    .map((file) => ({ label: file.path, value: file.path })),
);

const statusLabel = computed(() =>
  detail.value?.status === 0 ? '停用' : '启用',
);
const statusType = computed(() =>
  detail.value?.status === 0 ? ('warning' as const) : ('success' as const),
);

// ===================== Monaco 编辑器 =====================
const editorHost = ref<HTMLDivElement | null>(null);
let editor: Monaco.editor.IStandaloneCodeEditor | null = null;
let editorModel: Monaco.editor.ITextModel | null = null;
/** 程序化 setModel 期间禁止把内容变更标记为脏 */
let applyingContent = false;

function clearEditorModel() {
  editorModel?.dispose();
  editorModel = null;
  editor?.setModel(null);
  editor?.updateOptions({ readOnly: true });
  dirty.value = false;
}

function resetEditor() {
  activeFileId.value = null;
  activeFilePath.value = '';
  clearEditorModel();
  resetPreview();
}

/**
 * 编辑器容器位于 v-if="detail" 内，课程选中后才挂载；切换课程时容器会被替换。
 * 因此在打开文件时按当前 host 惰性创建/重建编辑器。
 */
function ensureEditor() {
  setupMonaco();
  const host = editorHost.value;
  if (!host) return;
  if (editor && editor.getDomNode() === host) return;
  editorModel?.dispose();
  editorModel = null;
  editor?.dispose();
  editor = monaco.editor.create(host, {
    automaticLayout: true,
    fontSize: 13,
    minimap: { enabled: false },
    readOnly: true,
    theme: 'vs',
    wordWrap: 'on',
  });
  editor.onDidChangeModelContent(() => {
    if (!applyingContent) dirty.value = true;
  });
}

onMounted(ensureEditor);

onBeforeUnmount(() => {
  editorModel?.dispose();
  editor?.dispose();
  editor = null;
  editorModel = null;
  resetPreview();
});

// ===================== 数据加载 =====================
/** 作业下拉：依赖课程，切换课程时重新拉取并重置选择 */
async function loadAssignments() {
  const courseId = selectedCourseId.value;
  assignments.value = [];
  selectedAssignmentId.value = null;
  if (!courseId) return;
  assignmentsLoading.value = true;
  try {
    assignments.value = await assignmentApi.listByCourse(courseId);
    const queryAssignmentId = Number(route.query.assignmentId) || 0;
    selectedAssignmentId.value =
      assignments.value.find((item) => item.id === queryAssignmentId)?.id ??
      assignments.value[0]?.id ??
      null;
  } catch {
    // 拦截器统一提示
  } finally {
    assignmentsLoading.value = false;
  }
}

/** 练习（上机题）下拉：复用题目管理分页列表 */
async function loadQuestions() {
  questionsLoading.value = true;
  try {
    // 用课程模板权限保护的专用端点：教师默认无 exam:question:list，
    // 且该端点只返回 id/名称/要求摘要，不暴露参考答案与客观题选项。
    questions.value = (await taskTemplateApi.questionOptions()) ?? [];
    const queryQuestionId = Number(route.query.questionId) || 0;
    selectedQuestionId.value =
      questions.value.find((item) => item.id === queryQuestionId)?.id ??
      questions.value[0]?.id ??
      null;
  } catch {
    // 拦截器统一提示
  } finally {
    questionsLoading.value = false;
  }
}

/**
 * 加载模板详情。preserveActive=true 时保留当前打开的文件（保存/上传/删除后刷新用），
 * 否则默认打开入口文件对应的文本文件，再回退第一个文本文件。
 */
async function loadDetail(preserveActive = false) {
  if (!currentTargetId.value) {
    detail.value = null;
    resetEditor();
    return;
  }
  const previousFileId = activeFileId.value;
  detailLoading.value = true;
  try {
    const data = await api.value.get();
    detail.value = data;
    entryPathDraft.value = data.entryPath ?? '';
    const files = data.files ?? [];
    const textFiles = files.filter((file) => !file.binary);

    if (preserveActive && previousFileId) {
      const previous = files.find((file) => file.id === previousFileId);
      if (previous) {
        await openFile(previous);
        return;
      }
    }
    resetEditor();
    const preferred =
      textFiles.find((file) => file.path === data.entryPath) ?? textFiles[0];
    if (preferred) await openFile(preferred);
  } catch {
    detail.value = null;
    resetEditor();
  } finally {
    detailLoading.value = false;
  }
}

watch(ownerKey, () => {
  void loadDetail();
});

watch(ownerType, (type) => {
  detail.value = null;
  resetEditor();
  if (type === 'ASSIGNMENT') {
    selectedAssignmentId.value = null;
    void loadAssignments();
  } else if (type === 'QUESTION') {
    if (questions.value.length) {
      selectedQuestionId.value = questions.value[0]?.id ?? null;
    } else {
      void loadQuestions();
    }
  }
});

watch(selectedCourseId, () => {
  if (ownerType.value === 'ASSIGNMENT') void loadAssignments();
});

// ===================== 文件查看 / 保存 =====================
const IMAGE_EXTENSIONS = new Set([
  'png',
  'jpg',
  'jpeg',
  'gif',
  'webp',
  'bmp',
  'svg',
  'avif',
]);

const IMAGE_MIME: Record<string, string> = {
  png: 'image/png',
  jpg: 'image/jpeg',
  jpeg: 'image/jpeg',
  gif: 'image/gif',
  webp: 'image/webp',
  bmp: 'image/bmp',
  svg: 'image/svg+xml',
  avif: 'image/avif',
};

function extensionOf(path: string): string {
  const name = path.split('/').pop() ?? path;
  const dot = name.lastIndexOf('.');
  return dot >= 0 ? name.slice(dot + 1).toLowerCase() : '';
}

/** 按扩展名判断是否为图片（大小写不敏感） */
function isImageFile(file: TemplateFileDTO): boolean {
  return IMAGE_EXTENSIONS.has(extensionOf(file.path));
}

/** 当前激活文件是否为可预览的二进制图片 */
const activeFileIsImage = computed(
  () => !!activeFile.value?.binary && isImageFile(activeFile.value),
);

/** 清理上一次预览：释放 object URL、清空状态，并使进行中的请求失效 */
function resetPreview() {
  previewRequestToken += 1;
  if (previewObjectUrl) {
    URL.revokeObjectURL(previewObjectUrl);
    previewObjectUrl = null;
  }
  previewUrl.value = '';
  imageError.value = false;
}

/**
 * 通过下载端点拉取图片字节，构造带正确 MIME 的 Blob 并生成 object URL 供 <n-image> 预览。
 * 该端点返回 application/octet-stream，显式指定 MIME 便于浏览器识别图片。
 */
async function loadImagePreview(file: TemplateFileDTO) {
  if (!currentTargetId.value) return;
  const token = previewRequestToken;
  try {
    const resp = await fetch(
      api.value.downloadUrl(file.id),
      {
        headers: {
          Authorization: `Bearer ${useAccessStore().accessToken ?? ''}`,
        },
      },
    );
    if (!resp.ok) throw new Error(`HTTP ${resp.status}`);
    const buf = await resp.arrayBuffer();
    // 请求已过期（用户切换了文件/课程），丢弃结果
    if (token !== previewRequestToken) return;
    const mime = IMAGE_MIME[extensionOf(file.path)] ?? 'application/octet-stream';
    const url = URL.createObjectURL(new Blob([buf], { type: mime }));
    // 保险起见再次释放，避免并发场景下残留旧 URL
    if (previewObjectUrl) URL.revokeObjectURL(previewObjectUrl);
    previewObjectUrl = url;
    previewUrl.value = url;
  } catch {
    if (token === previewRequestToken) {
      imageError.value = true;
      message.error('图片加载失败，请使用下载按钮获取原文件。');
    }
  }
}

async function openFile(file: TemplateFileDTO) {
  if (!currentTargetId.value) return;
  resetPreview();
  activeFileId.value = file.id;
  activeFilePath.value = file.path;
  fileLoading.value = true;
  try {
    // 等待 detail 渲染出编辑器容器后再惰性创建 Monaco
    await nextTick();
    ensureEditor();
    if (file.binary) {
      // 二进制文件只读：图片异步拉取预览，其余维持原只读行为
      clearEditorModel();
      if (isImageFile(file)) await loadImagePreview(file);
      return;
    }
    const data = await api.value.readFile(file.id);
    applyingContent = true;
    editorModel?.dispose();
    editorModel = markRaw(
      monaco.editor.createModel(
        data.content ?? '',
        languageForFileName(file.path),
        monaco.Uri.parse(`codify://template/${ownerKey.value}/${file.id}`),
      ),
    );
    editor?.updateOptions({ readOnly: false });
    editor?.setModel(editorModel);
    dirty.value = false;
  } catch {
    // 拦截器统一提示
  } finally {
    applyingContent = false;
    fileLoading.value = false;
  }
}

async function saveActiveFile() {
  const file = activeFile.value;
  if (!currentTargetId.value || !file || file.binary || !editorModel || saving.value)
    return;
  saving.value = true;
  try {
    await api.value.saveFile(file.id, editorModel.getValue());
    dirty.value = false;
    message.success('文件已保存');
    await loadDetail(true);
  } catch {
    // 拦截器统一提示
  } finally {
    saving.value = false;
  }
}

async function downloadFile(file: TemplateFileDTO) {
  if (!currentTargetId.value) return;
  try {
    // 该端点返回二进制流，需 fetch + blob 并手动携带 Bearer（不走 requestClient）
    const resp = await fetch(
      api.value.downloadUrl(file.id),
      {
        headers: {
          Authorization: `Bearer ${useAccessStore().accessToken ?? ''}`,
        },
      },
    );
    if (!resp.ok) throw new Error(`HTTP ${resp.status}`);
    const blob = await resp.blob();
    const a = document.createElement('a');
    a.href = URL.createObjectURL(blob);
    a.download = file.path.split('/').pop() || file.path;
    a.click();
    URL.revokeObjectURL(a.href);
  } catch {
    message.error('下载失败');
  }
}

// ===================== 入口文件 / 状态 =====================
async function onEntryPathChange(value: string) {
  if (!currentTargetId.value) return;
  entryPathDraft.value = value;
  try {
    await api.value.update({ entryPath: value });
    message.success('入口文件已更新');
    await loadDetail(true);
  } catch {
    entryPathDraft.value = detail.value?.entryPath ?? '';
  }
}

async function onStatusChange(value: boolean) {
  if (!currentTargetId.value) return;
  // 尚未配置模板时禁止切换状态（后端 update 会抛 NOT_FOUND）
  if (detail.value?.configured === false) {
    message.warning('请先上传模板文件，再启用模板');
    await loadDetail(true);
    return;
  }
  try {
    await api.value.update({ status: value ? 1 : 0 });
    message.success('模板状态已更新');
    await loadDetail(true);
  } catch {
    // 拦截器统一提示
  }
}

// ===================== 上传 =====================
async function handleFilesUpload(options: UploadCustomRequestOptions) {
  const file = options.file.file;
  if (!file || !currentTargetId.value) {
    options.onError();
    return;
  }
  uploadLoading.value = true;
  try {
    await api.value.uploadFiles([file], overwrite.value);
    options.onFinish();
    message.success(`已上传：${file.name}`);
    await loadDetail(true);
  } catch {
    options.onError();
    // 拦截器统一提示
  } finally {
    uploadLoading.value = false;
  }
}

function pickArchiveFile() {
  archiveInput.value?.click();
}

async function onArchiveChange(event: Event) {
  const input = event.target as HTMLInputElement;
  const file = input.files?.[0];
  input.value = '';
  if (!file || !currentTargetId.value) return;
  archiveLoading.value = true;
  try {
    await api.value.importArchive(file, overwrite.value);
    message.success('压缩包导入完成');
    await loadDetail(true);
  } catch {
    // 拦截器统一提示（同名冲突时勾选「覆盖同名文件」重试）
  } finally {
    archiveLoading.value = false;
  }
}

// ===================== 删除 =====================
function removeTemplate() {
  if (!currentTargetId.value) return;
  dialog.warning({
    title: '删除模板',
    content: '删除后该对象将回退内置模板，且不可恢复。确定删除吗？',
    positiveText: '删除',
    negativeText: '取消',
    async onPositiveClick() {
      try {
        await api.value.remove();
        message.success('模板已删除');
        await loadDetail();
      } catch {
        // 拦截器统一提示
      }
    },
  });
}

function removeFile(file: TemplateFileDTO) {
  if (!currentTargetId.value) return;
  dialog.warning({
    title: '删除文件',
    content: `确定从模板中删除 ${file.path} 吗？`,
    positiveText: '删除',
    negativeText: '取消',
    async onPositiveClick() {
      try {
        await api.value.deleteFile(file.id);
        message.success('文件已删除');
        if (activeFileId.value === file.id) resetEditor();
        await loadDetail();
      } catch {
        // 拦截器统一提示
      }
    },
  });
}

function formatBytes(bytes: number) {
  if (!bytes) return '0 B';
  const units = ['B', 'KB', 'MB', 'GB'];
  let value = bytes;
  let index = 0;
  while (value >= 1024 && index < units.length - 1) {
    value /= 1024;
    index += 1;
  }
  return `${value.toFixed(index === 0 ? 0 : 1)} ${units[index]}`;
}

// ===================== 模板文件目录树 =====================
interface TemplateDirNode {
  type: 'dir';
  /** 目录名（末段，展示用） */
  name: string;
  /** 目录全路径（作为 key 与层级定位） */
  path: string;
  children: TemplateTreeNode[];
}

interface TemplateFileNode {
  type: 'file';
  /** 文件名（basename，展示用） */
  name: string;
  path: string;
  /** 原始文件对象引用，不修改数据源 */
  file: TemplateFileDTO;
}

type TemplateTreeNode = TemplateDirNode | TemplateFileNode;

function compareNodes(a: TemplateTreeNode, b: TemplateTreeNode): number {
  // 目录在前、文件在后，各自按名称字母序
  if (a.type !== b.type) return a.type === 'dir' ? -1 : 1;
  return a.name.localeCompare(b.name);
}

/**
 * 将扁平的 detail.files 按 '/' 拆成任意层级的目录树；不改动数据源。
 * 文件节点保留原 file 引用，目录节点通过 path 去重并累积 children。
 */
const fileTree = computed<TemplateTreeNode[]>(() => {
  const roots: TemplateTreeNode[] = [];
  const dirs = new Map<string, TemplateDirNode>();

  for (const file of detail.value?.files ?? []) {
    const segments = file.path.split('/').filter(Boolean);
    let siblings = roots;
    let dirPath = '';

    // 除末段（文件名）外，逐段创建/复用目录节点
    for (let i = 0; i < segments.length - 1; i += 1) {
      const segment = segments[i]!;
      dirPath = dirPath ? `${dirPath}/${segment}` : segment;
      let dir = dirs.get(dirPath);
      if (!dir) {
        dir = { type: 'dir', name: segment, path: dirPath, children: [] };
        dirs.set(dirPath, dir);
        siblings.push(dir);
      }
      siblings = dir.children;
    }

    const name = segments[segments.length - 1] ?? file.path;
    siblings.push({ type: 'file', name, path: file.path, file });
  }

  const sortTree = (nodes: TemplateTreeNode[]) => {
    nodes.sort(compareNodes);
    for (const node of nodes) {
      if (node.type === 'dir') sortTree(node.children);
    }
  };
  sortTree(roots);
  return roots;
});

/**
 * 递归渲染任意深度的目录与文件，复用工作台文件树的视觉模式（details/summary + 缩进）。
 * 目录可展开/折叠并显示直接子项数；文件沿用原有点击打开、下载/删除按钮与高亮行为。
 */
const TemplateTreeNodeItem = defineComponent({
  name: 'TemplateTreeNodeItem',
  props: {
    depth: { default: 0, type: Number },
    node: { required: true, type: Object as PropType<TemplateTreeNode> },
  },
  setup(props) {
    const indent = (depth: number) => ({ paddingLeft: `${8 + depth * 16}px` });

    const renderNode = (node: TemplateTreeNode, depth: number): VNode => {
      if (node.type === 'dir') {
        return h(
          'details',
          { class: 'px-1', key: node.path },
          [
            h(
              'summary',
              {
                class:
                  'cursor-pointer rounded px-2 py-1 text-sm font-medium hover:bg-gray-100 dark:hover:bg-gray-700',
                style: indent(depth),
                title: node.path,
              },
              [
                `${node.name}/`,
                h(
                  'span',
                  { class: 'ml-1 text-xs font-normal text-gray-400' },
                  `(${node.children.length})`,
                ),
              ],
            ),
            ...node.children.map((child) => renderNode(child, depth + 1)),
          ],
        );
      }

      const file = node.file;
      return h(
        'div',
        {
          class: [
            'flex w-full cursor-pointer items-center justify-between gap-2 rounded px-2 py-1 text-sm',
            // 选中态：浅色底纹 + 深色文字（不用 dark: 变体，明暗主题下都清晰可读）
            activeFileId.value === file.id
              ? 'bg-primary-50 font-medium text-primary-700'
              : 'text-gray-700 hover:bg-gray-100 dark:text-gray-200 dark:hover:bg-gray-700',
          ],
          key: file.id,
          onClick: () => void openFile(file),
          style: indent(depth),
          title: file.path,
        },
        [
          h('div', { class: 'min-w-0 flex-1' }, [
            h('div', { class: 'truncate' }, node.name),
            h(
              'div',
              { class: 'text-xs text-gray-400' },
              formatBytes(file.sizeBytes ?? 0),
            ),
          ]),
          h(
            NSpace,
            { align: 'center', size: 4 },
            {
              default: () => [
                file.binary
                  ? h(NTag, { size: 'tiny', type: 'warning' }, () => '二进制')
                  : null,
                file.binary
                  ? h(
                      NButton,
                      {
                        onClick: (event: MouseEvent) => {
                          event.stopPropagation();
                          void downloadFile(file);
                        },
                        quaternary: true,
                        size: 'tiny',
                        title: '下载',
                      },
                      { icon: () => h(NIcon, null, () => h(DownloadIcon)) },
                    )
                  : null,
                h(
                  NButton,
                  {
                    onClick: (event: MouseEvent) => {
                      event.stopPropagation();
                      void removeFile(file);
                    },
                    quaternary: true,
                    size: 'tiny',
                    title: '删除文件',
                    type: 'error',
                  },
                  { icon: () => h(NIcon, null, () => h(DeleteIcon)) },
                ),
              ],
            },
          ),
        ],
      );
    };

    return () => renderNode(props.node, props.depth);
  },
});

onMounted(async () => {
  await courseStore.loadCourses();
  // 从课程 / 作业页跳转带 courseId 时，把顶栏课程切到该课程
  const queryCourseId = Number(route.query.courseId) || 0;
  if (
    queryCourseId &&
    queryCourseId !== courseStore.currentCourseId &&
    courseStore.courses.some((course) => course.id === queryCourseId)
  ) {
    courseStore.setCourse(queryCourseId);
  }
  // 课程未变化时 watch 不会触发，这里补一次首屏加载
  await nextTick();
  if (!detail.value && !detailLoading.value) {
    if (ownerType.value === 'ASSIGNMENT' && !assignments.value.length) {
      await loadAssignments();
    }
    await loadDetail();
  }
});
</script>

<template>
  <div class="p-4">
    <!-- 模板归属：课程 / 作业 / 练习 三个主标签页，页内关联具体对象 -->
    <div
      class="mb-3 rounded-lg border border-gray-200 px-3 dark:border-gray-700"
    >
      <n-tabs
        v-model:value="ownerType"
        type="line"
        :animated="false"
        class="template-owner-tabs"
      >
        <n-tab-pane name="COURSE" tab="课程">
          <div class="flex flex-wrap items-center gap-2 pb-3 pt-1">
            <span class="whitespace-nowrap text-xs text-gray-500">关联课程</span>
            <n-tag
              v-if="currentCourseName"
              size="small"
              type="primary"
              :bordered="false"
            >
              {{ currentCourseName }}
            </n-tag>
            <span v-else class="text-xs text-amber-500">
              未选择课程，请使用页面顶部的全局课程选择器
            </span>
          </div>
        </n-tab-pane>

        <n-tab-pane name="ASSIGNMENT" tab="作业">
          <div class="flex flex-wrap items-center gap-2 pb-3 pt-1">
            <span class="whitespace-nowrap text-xs text-gray-500">关联作业</span>
            <n-select
              v-model:value="selectedAssignmentId"
              :options="assignmentOptions"
              :loading="assignmentsLoading"
              :disabled="!selectedCourseId"
              size="small"
              placeholder="请选择作业"
              style="width: 300px"
            />
            <span v-if="!selectedCourseId" class="text-xs text-amber-500">
              请先在页面顶部选择课程
            </span>
          </div>
        </n-tab-pane>

        <n-tab-pane name="QUESTION" tab="练习">
          <div class="flex flex-wrap items-center gap-2 pb-3 pt-1">
            <span class="whitespace-nowrap text-xs text-gray-500">关联练习</span>
            <n-select
              v-model:value="selectedQuestionId"
              :options="questionOptions"
              :loading="questionsLoading"
              size="small"
              placeholder="请选择练习题目"
              style="width: 320px"
            />
          </div>
        </n-tab-pane>
      </n-tabs>
    </div>

    <n-spin :show="detailLoading">
      <template v-if="detail">
        <n-tabs v-model:value="activeTab" type="line" animated class="mb-2">
          <n-tab-pane name="files" tab="模板文件与编辑">
            <div class="grid gap-4 lg:grid-cols-[300px_minmax(0,1fr)]">
              <n-card title="模板文件" size="small">
                <div v-if="fileTree.length" class="px-1">
                  <TemplateTreeNodeItem
                    v-for="node in fileTree"
                    :key="node.path"
                    :depth="0"
                    :node="node"
                  />
                </div>
                <n-empty v-else description="暂无文件，请到「上传与导入」标签页添加" />
              </n-card>

              <n-card
                :title="activeFilePath ? `编辑：${activeFilePath}` : '文件编辑'"
                size="small"
              >
                <template #header-extra>
                  <n-space align="center" v-if="activeFile && !activeFile.binary">
                    <n-tag v-if="dirty" size="tiny" type="warning">未保存</n-tag>
                    <n-button
                      size="tiny"
                      type="primary"
                      :loading="saving"
                      :disabled="!dirty"
                      @click="saveActiveFile"
                    >
                      <template #icon><n-icon><SaveIcon /></n-icon></template>
                      保存
                    </n-button>
                  </n-space>
                  <n-button
                    v-else-if="activeFile && activeFile.binary"
                    size="tiny"
                    @click="downloadFile(activeFile)"
                  >
                    <template #icon><n-icon><DownloadIcon /></n-icon></template>
                    下载
                  </n-button>
                </template>

                <n-spin :show="fileLoading">
                  <div
                    ref="editorHost"
                    class="h-[calc(100vh-360px)] min-h-[360px] w-full rounded border border-gray-200"
                    :class="{ hidden: !activeFilePath || activeFileIsImage }"
                  ></div>
                  <n-empty
                    v-if="!activeFilePath"
                    description="点击左侧文本文件查看并编辑内容"
                  />
                  <template v-else-if="activeFileIsImage">
                    <n-image
                      v-if="previewUrl && !imageError"
                      :src="previewUrl"
                      object-fit="contain"
                      class="rounded border border-gray-200"
                      style="max-width: 100%; max-height: 480px"
                      preview
                    />
                    <div v-else-if="imageError" class="mt-2 text-xs text-red-500">
                      图片加载失败，请使用右上角下载按钮获取原文件。
                    </div>
                  </template>
                  <div
                    v-else-if="activeFile?.binary"
                    class="mt-2 text-xs text-gray-400"
                  >
                    二进制文件只读，请使用下载按钮获取原文件。
                  </div>
                </n-spin>
              </n-card>
            </div>
          </n-tab-pane>

          <n-tab-pane name="upload" tab="上传与导入">
            <n-card size="small">
              <n-space align="center">
                <n-upload
                  :show-file-list="false"
                  :custom-request="handleFilesUpload"
                  multiple
                >
                  <n-button size="small" :loading="uploadLoading">
                    <template #icon><n-icon><AddIcon /></n-icon></template>
                    上传文件
                  </n-button>
                </n-upload>
                <n-button
                  size="small"
                  :loading="archiveLoading"
                  @click="pickArchiveFile"
                >
                  <template #icon><n-icon><FileIcon /></n-icon></template>
                  导入 zip
                </n-button>
                <input
                  ref="archiveInput"
                  type="file"
                  accept=".zip"
                  class="hidden"
                  @change="onArchiveChange"
                />
                <n-checkbox v-model:checked="overwrite">覆盖同名文件</n-checkbox>
              </n-space>
              <div class="mt-3 text-xs text-gray-400">
                可多选文件上传，或直接导入 zip 压缩包；勾选「覆盖同名文件」时会替换路径相同的文件，
                未勾选则同名文件上传会被拒绝。
              </div>
            </n-card>
          </n-tab-pane>
        </n-tabs>

        <!-- 模板概览：压缩为底部一行，保留入口文件与启用开关 -->
        <div
          class="flex flex-wrap items-center gap-x-5 gap-y-2 rounded-lg border border-gray-200 bg-gray-50/60 px-4 py-2 text-xs dark:border-gray-700 dark:bg-gray-900/40"
        >
          <span class="flex items-center gap-1.5">
            <span class="text-gray-400">状态</span>
            <n-tag :type="statusType" size="tiny">{{ statusLabel }}</n-tag>
          </span>
          <span><span class="text-gray-400">入口</span> {{ detail.entryPath || '-' }}</span>
          <span><span class="text-gray-400">文件</span> {{ detail.fileCount ?? 0 }}</span>
          <span><span class="text-gray-400">大小</span> {{ formatBytes(detail.totalBytes ?? 0) }}</span>
          <span><span class="text-gray-400">更新</span> {{ detail.updatedAt || '-' }}</span>
          <span class="ml-auto flex flex-wrap items-center gap-2">
            <n-select
              v-model:value="entryPathDraft"
              :options="entryPathOptions"
              size="tiny"
              placeholder="入口文件"
              style="width: 180px"
              @update:value="onEntryPathChange"
            />
            <n-switch
              :value="detail.status === 1"
              size="small"
              @update:value="onStatusChange"
            />
            <n-popconfirm @positive-click="removeTemplate">
              <template #trigger>
                <n-button size="tiny" type="error" quaternary>删除模板</n-button>
              </template>
              确定删除该对象的整套案例模板吗？删除后不可恢复。
            </n-popconfirm>
          </span>
        </div>
      </template>

      <n-empty
        v-else-if="!detailLoading"
        :description="emptyHint"
        class="py-10"
      />
    </n-spin>
  </div>
</template>
