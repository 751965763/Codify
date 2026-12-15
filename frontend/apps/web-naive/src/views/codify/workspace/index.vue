<script setup lang="ts">
/**
 * 编程工作台（Sprint 2，SRS 原型一.2 / FR-02-03 / FR-02-06 / FR-03-06）。
 *
 * 布局：左侧文件树 | 中部 Monaco 多文件标签页 | 右侧独立源预览 iframe；
 * 顶部命令栏（Ctrl+K）暴露「保存快照 / 提交作业 / 一键求助 / 查看批注」四个入口
 * （Sprint 2 为骨架，快照/提交/求助/批注分别在 Sprint 3/4/5 接通）。
 *
 * 关键实现：
 * - Monaco worker 经 Vite ?worker 内联打包（Sprint 0 PoC 结论，断外网可用）；
 * - 自动保存：输入防抖 800ms → PUT；断网时本地暂存（localStorage 队列）恢复后重放
 *   （FR-02-09）；服务端内容比本地新时提示用户选择（覆盖 / 重新加载）；
 * - 预览 iframe：sandbox 仅 allow-scripts 系列，无 allow-same-origin（FR-02-06）。
 */
defineOptions({ name: 'WorkspacePage' });

import {
  computed,
  defineComponent,
  h,
  markRaw,
  nextTick,
  onBeforeUnmount,
  onMounted,
  ref,
  shallowRef,
  watch,
  type PropType,
  type VNode,
} from 'vue';
import { onBeforeRouteLeave, useRoute, useRouter } from 'vue-router';

import {
  NButton,
  NDrawer,
  NEmpty,
  NIcon,
  NInput,
  NModal,
  NPopover,
  NSelect,
  NSplit,
  NSpin,
  NTag,
  NTooltip,
  useDialog,
  useMessage,
} from 'naive-ui';

import type * as Monaco from 'monaco-editor';

import { useAccessStore } from '@vben/stores';

import {
  CommandIcon,
  ExportIcon,
  HelpIcon,
  HistoryIcon,
  MessageIcon,
  RocketIcon,
  SaveIcon,
  SendIcon,
  UploadIcon,
} from '../icons';

import { workspaceApi, type WorkspaceApi } from '#/api/codify/workspace';
import { examRecordApi } from '#/api/codify/exam-record';
import {
  taskTemplateApi,
  type TaskTemplateApi,
} from '#/api/codify/task-template';
import {
  examQuestionApi,
  type ExamPracticeQuestionDTO,
} from '#/api/codify/exam-question';
import { snapshotApi } from '#/api/codify/snapshot';
import { languageForFileName, monaco, setupMonaco } from '#/codify/editor/monaco';
import SnapshotPanel from './components/SnapshotPanel.vue';
import SubmitDialog from './components/SubmitDialog.vue';
import HelpDialog from './components/HelpDialog.vue';

const route = useRoute();
const router = useRouter();
const message = useMessage();
const dialog = useDialog();

// 普通入口（我的课程 → 进入实验）只带 ?courseId=1、workspaceId 为占位 0，
// 工作区在本页创建后再回填；正常路由进入时直接取参数。
const workspaceId = ref(Number(route.params.workspaceId) || 0);

/**
 * 全屏模式：从「我的课程 → 进入实验」以新标签页打开时携带 ?fullscreen=1，
 * 根节点改为 fixed 覆盖整个视口，不再被后台侧边栏/顶栏压缩，编辑器获得
 * 尽可能大的工作面积（关闭标签页即退出）。
 *
 * zIndex 必须高于 Vben 布局外壳（header/sidebar 约 200~210），否则顶部
 * 命令栏（发布/操作等按钮）会被布局顶栏盖住；同时必须低于 Naive UI
 * 弹层（默认 2000），否则「操作」下拉菜单与对话框会被压在下面。
 */
const isFullscreen = computed(() => route.query.fullscreen === '1');
const practiceRecordId = computed(() => Number(route.query.recordId) || 0);
const practiceQuestionId = computed(() => Number(route.query.questionId) || 0);
const assignmentIdQuery = computed(() => Number(route.query.assignmentId) || 0);
const isPracticeMode = computed(() => practiceRecordId.value > 0);
const isPracticeReview = computed(() => route.query.review === '1');
const practiceSubmitting = ref(false);
const questionDrawerShow = ref(false);
const questionLoading = ref(false);
const practiceQuestion = ref<ExamPracticeQuestionDTO | null>(null);

async function openQuestionDrawer() {
  questionDrawerShow.value = true;
  if (!practiceQuestionId.value || practiceQuestion.value) return;
  questionLoading.value = true;
  try {
    practiceQuestion.value = await examQuestionApi.getPracticeQuestion(
      practiceQuestionId.value,
    );
  } catch {
    // 拦截器统一处理
  } finally {
    questionLoading.value = false;
  }
}

async function submitPractice() {
  if (!practiceRecordId.value || practiceSubmitting.value) return;
  dialog.warning({
    title: '提交练习',
    content: '提交会保存当前代码快照并结束本次练习，确定提交吗？',
    positiveText: '提交并关闭',
    negativeText: '继续编辑',
    async onPositiveClick() {
      if (practiceSubmitting.value) return;
      practiceSubmitting.value = true;
      try {
        if (!(await flushAllTabs())) {
          message.error('仍有文件未保存，请检查版本冲突或网络连接');
          return;
        }
        await examRecordApi.submitCodePractice(practiceRecordId.value);
        message.success('练习已提交');
        questionDrawerShow.value = false;
        window.close();
        await router.push('/exam/records');
      } catch {
        // 拦截器统一处理
      } finally {
        practiceSubmitting.value = false;
      }
    },
  });
}

// ===================== 状态 =====================
const loading = ref(true);
const workspace = ref<WorkspaceApi.WorkspaceDTO | null>(null);
const tree = ref<WorkspaceApi.TreeNode | null>(null);
const previewInfo = ref<WorkspaceApi.PreviewInfo | null>(null);
const previewKey = ref(0);

// ===================== 课程活动模板（作业 / 练习） =====================
interface TaskTemplateTarget {
  ownerType: TaskTemplateApi.OwnerType;
  ownerId: number;
}

/** 下拉中代表「回到课程案例模板」的固定值 */
const NO_TEMPLATE_KEY = '__course_default__';
/** 课程案例模板入口（切换活动模板时保持原始值，不受返回 DTO 影响） */
const courseEntryPath = ref<null | string>(null);
/** 已播种的活动模板入口（优先于课程模板 entryPath 打开） */
const activeTemplateEntryPath = ref<null | string>(null);
/** 当前 dropdown 选中的活动模板，key = `${ownerType}:${ownerId}` */
const selectedTemplateKey = ref<null | string>(null);
const availableTemplates = ref<TaskTemplateApi.TaskTemplateAvailableDTO[]>([]);
const templatesLoading = ref(false);

/** URL 活动目标：练习 questionId 优先，其次作业 assignmentId */
const activeTemplateTarget = computed<TaskTemplateTarget | null>(() => {
  if (practiceQuestionId.value > 0) {
    return { ownerType: 'QUESTION', ownerId: practiceQuestionId.value };
  }
  if (assignmentIdQuery.value > 0) {
    return { ownerType: 'ASSIGNMENT', ownerId: assignmentIdQuery.value };
  }
  return null;
});

const templateOptions = computed(() => [
  { label: '默认（课程案例模板）', value: NO_TEMPLATE_KEY },
  ...availableTemplates.value.map((item) => ({
    label: `${item.ownerType === 'ASSIGNMENT' ? '作业' : '练习'}：${item.label}`,
    value: `${item.ownerType}:${item.ownerId}`,
  })),
]);

function templateKey(target: TaskTemplateTarget) {
  return `${target.ownerType}:${target.ownerId}`;
}

// 容器化 IDE（课程级开关：CODE_SERVER 时主编辑区交给 code-server iframe）
const ideInfo = ref<null | WorkspaceApi.IdeInfo>(null);
const ideFrameKey = ref(0);
/** 当前 iframe 对应的工作区 ID（路由切换后仍能正确释放旧容器） */
let ideWorkspaceId: null | number = null;
let ideHeartbeatTimer: null | ReturnType<typeof setInterval> = null;

/** 是否使用 code-server：课程开启且后端未降级（总开关关闭时后端返回 MONACO）。 */
const useCodeServer = computed(
  () =>
    workspace.value?.ideMode === 'CODE_SERVER' &&
    ideInfo.value?.mode !== 'MONACO',
);

// 发布（复制到 nginx 发布目录）
const publishShow = ref(false);
const publishLoading = ref(false);
const publishResult = ref<null | WorkspaceApi.PublishResult>(null);

interface Tab {
  dirty: boolean;
  applyingServer: boolean;
  conflict: boolean;
  offline: boolean;
  revision: number;
  savedRevision: number;
  /** 服务端内容版本（冲突检测） */
  serverUpdatedAt: string;
  /** ⚠️ Monaco model 必须 markRaw：进入 Vue 深度响应式会触发 Proxy 死循环 */
  model: Monaco.editor.ITextModel | null;
  path: string;
  saving: boolean;
}

const tabs = shallowRef<Tab[]>([]);
const activeTab = ref<string>('');
const editorHost = ref<HTMLDivElement | null>(null);
let editor: Monaco.editor.IStandaloneCodeEditor | null = null;

interface OfflineEntry {
  content: string;
  expectedUpdatedAt: string;
}

/** 断网暂存队列：path -> 内容与服务端版本（FR-02-09） */
const OFFLINE_KEY = computed(() => `codify-ws-offline-${workspaceId.value}`);
let offlineQueue: Record<string, OfflineEntry> = {};
const saveChains = new Map<string, Promise<boolean>>();
let offlineFlush: Promise<void> | null = null;

// ===================== Monaco =====================
async function initEditor() {
  setupMonaco();
  if (!editorHost.value || editor) return;
  const activeModel = findTab(activeTab.value)?.model ?? null;
  editor = monaco.editor.create(editorHost.value, {
    automaticLayout: true,
    fontSize: 14,
    lineNumbers: 'on',
    minimap: { enabled: true },
    theme: 'vs',
    wordWrap: 'on',
    readOnly: isPracticeReview.value,
    model: activeModel,
  });
  // Ctrl+S 保存当前文件（FR-03-06 命令栏快捷键之外的编辑器级快捷键）
  editor.addCommand(monaco.KeyMod.CtrlCmd | monaco.KeyCode.KeyS, () => {
    void saveTab(activeTab.value, true);
  });
  editor.onDidChangeModelContent(() => {
    const tab = findTab(activeTab.value);
    if (tab && !tab.applyingServer) {
      tab.dirty = true;
      tab.revision += 1;
      scheduleSave(activeTab.value);
    }
  });
}

function findTab(path: string) {
  return tabs.value.find((t) => t.path === path);
}

// ===================== 文件树 =====================
interface FlatNode {
  children: FlatNode[];
  dir: boolean;
  path: string;
}

function flatten(node: WorkspaceApi.TreeNode): FlatNode {
  return {
    children: (node.children ?? []).map(flatten),
    dir: node.dir,
    path: node.path,
  };
}

const flatTree = computed<FlatNode | null>(() =>
  tree.value ? flatten(tree.value) : null,
);

/**
 * 文件树节点：递归渲染任意深度的目录与文件。
 * 通过闭包复用本页的 openFile / onNodeAction / 右键菜单状态，保持既有交互。
 */
const TreeNodeItem = defineComponent({
  name: 'TreeNodeItem',
  props: {
    depth: { default: 0, type: Number },
    node: { required: true, type: Object as PropType<FlatNode> },
  },
  setup(props) {
    const indent = (depth: number) => ({ paddingLeft: `${8 + depth * 16}px` });

    const renderNode = (node: FlatNode, depth: number): VNode => {
      if (node.dir) {
        return h(
          NPopover,
          {
            key: node.path,
            onClickoutside: closeContextMenu,
            placement: 'bottom-start',
            show: contextMenuPath.value === node.path,
            trigger: 'manual',
          },
          {
            default: () =>
              isPracticeReview.value
                ? null
                : h(
                    NButton,
                    {
                      onClick: () => {
                        onNodeAction(node, 'delete');
                        closeContextMenu();
                      },
                      size: 'small',
                      type: 'error',
                    },
                    () => '删除目录',
                  ),
            trigger: () =>
              h('details', { class: 'px-1' }, [
                h(
                  'summary',
                  {
                    class:
                      'cursor-pointer rounded px-2 py-1 text-sm font-medium hover:bg-gray-100 dark:hover:bg-gray-700',
                    onContextmenu: (event: MouseEvent) => {
                      event.preventDefault();
                      contextMenuPath.value = node.path;
                    },
                    style: indent(depth),
                  },
                  `${node.path.split('/').pop()}/`,
                ),
                ...node.children.map((child) => renderNode(child, depth + 1)),
              ]),
          },
        );
      }

      return h(
        NPopover,
        {
          key: node.path,
          onClickoutside: closeContextMenu,
          placement: 'bottom-start',
          show: contextMenuPath.value === node.path,
          trigger: 'manual',
        },
        {
          default: () =>
            isPracticeReview.value
              ? null
              : h(
                  NButton,
                  {
                    onClick: () => {
                      onNodeAction(node, 'delete');
                      closeContextMenu();
                    },
                    size: 'small',
                    type: 'error',
                  },
                  () => (depth === 0 ? '删除' : '删除文件'),
                ),
          trigger: () =>
            h(
              'div',
              {
                class: [
                  'cursor-pointer truncate rounded px-2 py-1 text-sm',
                  // 选中态：浅色底纹 + 深色文字。刻意不用 dark: 变体——
                  // 该组合在明暗两种主题下都是浅底深字，不会出现浅底浅字看不见。
                  activeTab.value === node.path
                    ? 'bg-primary-50 font-medium text-primary-700'
                    : 'text-gray-700 hover:bg-gray-100 dark:text-gray-200 dark:hover:bg-gray-700',
                ],
                onClick: () => {
                  void openFile(node.path);
                  closeContextMenu();
                },
                onContextmenu: (event: MouseEvent) => {
                  event.preventDefault();
                  contextMenuPath.value = node.path;
                },
                style: indent(depth),
              },
              node.path.split('/').pop(),
            ),
        },
      );
    };

    return () => renderNode(props.node, props.depth);
  },
});

/** 收集文件树中所有文件路径（跳过目录），用于校验默认打开文件是否真实存在 */
function collectFilePaths(node: WorkspaceApi.TreeNode | null): string[] {
  const paths: string[] = [];
  const walk = (current: WorkspaceApi.TreeNode) => {
    if (!current.dir && current.path) paths.push(current.path);
    (current.children ?? []).forEach(walk);
  };
  if (node) walk(node);
  return paths;
}

/**
 * 默认打开文件优先级：route.query.file > 活动模板 entryPath > 课程案例模板 entryPath
 * > index.html。候选必须真实存在于当前文件树中，否则依次回退；都不存在时取第一个文件。
 */
function resolveInitialFilePath(
  filePaths: string[],
  entryPath?: string | null,
  templateEntryPath?: string | null,
  excludePrefixes: string[] = [],
): string | null {
  const queryFile = typeof route.query.file === 'string' ? route.query.file : '';
  const pool = excludePrefixes.length
    ? filePaths.filter(
        (p) => !excludePrefixes.some((prefix) => p.startsWith(prefix)),
      )
    : filePaths;
  const candidates = [
    queryFile,
    templateEntryPath ?? '',
    entryPath ?? '',
    'index.html',
  ];
  for (const candidate of candidates) {
    if (candidate && pool.includes(candidate)) return candidate;
  }
  // 有排除条件时不再回退到被排除的活动模板文件，避免"切回默认"看起来没生效
  return excludePrefixes.length ? null : (filePaths[0] ?? null);
}

async function loadWorkspaceData() {
  loading.value = true;
  try {
    if (isPracticeReview.value) {
      const files = await examRecordApi.listPracticeCodeFiles(practiceRecordId.value);
      tree.value = {
        children: files.map((file) => ({
          children: [],
          dir: false,
          path: file.path,
          size: file.size,
        })),
        dir: true,
        path: '',
        size: 0,
      };
      // 练习回看无工作区详情（拿不到 entryPath）：?file > index.html > files[0]
      const initialFile = resolveInitialFilePath(
        files.map((file) => file.path),
      );
      if (initialFile) await openFile(initialFile);
      return;
    }
    const ws = await workspaceApi.getWorkspace(workspaceId.value);
    workspace.value = ws;
    courseEntryPath.value = ws.entryPath ?? null;
    // 每次加载都重置活动模板状态，避免切换工作区后残留上一处的入口文件
    activeTemplateEntryPath.value = null;
    selectedTemplateKey.value = null;
    availableTemplates.value = [];
    // 练习/作业入口：先幂等播种模板（CREATE_NEW，绝不覆盖学生代码），
    // 再决定默认打开哪个文件；播种发生在拉取文件树之前，树里能看到新文件。
    const target = activeTemplateTarget.value;
    if (target) await applyTaskTemplate(target, false);
    void loadAvailableTemplates();
    // 课程级开关：CODE_SERVER 时向 sandbox-manager 申请学生专属容器（池化复用，
    // 首次进入需启动容器，可能耗时 10–30 秒）；失败时降级为内置 Monaco。
    if (ws.ideMode === 'CODE_SERVER') {
      try {
        ideInfo.value = await workspaceApi.ide(workspaceId.value);
        ideWorkspaceId = workspaceId.value;
      } catch {
        ideInfo.value = { heartbeatSeconds: 300, mode: 'MONACO', url: null };
      }
    } else {
      ideInfo.value = null;
    }
    const [treeData, preview] = await Promise.all([
      workspaceApi.tree(workspaceId.value),
      workspaceApi.preview(workspaceId.value),
    ]);
    tree.value = treeData;
    previewInfo.value = preview;
    previewKey.value += 1;
    // 默认打开文件：?file > 活动模板 entryPath > 课程模板 entryPath > index.html
    // （code-server 模式下在 iframe 内完成）。tree 加载完成后再判断，避免打开不存在的文件。
    if (!useCodeServer.value && !activeTab.value) {
      const initialFile = resolveInitialFilePath(
        collectFilePaths(treeData),
        courseEntryPath.value,
        activeTemplateEntryPath.value,
      );
      if (initialFile) await openFile(initialFile);
    }
    startIdeHeartbeat();
  } finally {
    loading.value = false;
  }
}

// ===================== 文件打开 / 保存 =====================
async function openFile(path: string) {
  if (findTab(path)) {
    activeTab.value = path;
    showTab(path);
    return;
  }
  let content: string;
  let updatedAt: string;
  if (isPracticeReview.value) {
    const file = await examRecordApi.readPracticeCodeFile(practiceRecordId.value, path);
    content = file.content;
    updatedAt = '';
  } else {
    const file = await workspaceApi.readFile(workspaceId.value, path);
    content = file.content;
    updatedAt = file.updatedAt;
  }
  const model = markRaw(
    monaco.editor.createModel(
      content,
      languageForFileName(path),
      monaco.Uri.parse(`codify://ws${workspaceId.value}/${path}`),
    ),
  );
  tabs.value = [
    ...tabs.value,
    {
      applyingServer: false,
      conflict: false,
      dirty: false,
      model,
      offline: false,
      path,
      revision: 0,
      savedRevision: 0,
      saving: false,
      serverUpdatedAt: updatedAt,
    },
  ];
  activeTab.value = path;
  showTab(path);
}

function showTab(path: string) {
  const tab = findTab(path);
  if (tab?.model && editor) {
    editor.setModel(tab.model);
  }
}

async function closeTab(path: string, force = false) {
  const idx = tabs.value.findIndex((t) => t.path === path);
  if (idx < 0) return;
  const tab = tabs.value[idx];
  if (!tab) return;
  if (tab.dirty && !force) {
    dialog.warning({
      title: '未保存的修改',
      content: `「${path}」有未保存的修改，关闭前要保存吗？`,
      positiveText: '保存并关闭',
      negativeText: '直接关闭',
      onPositiveClick: async () => {
        if (await saveTab(path, true)) {
          await closeTab(path, true);
        }
      },
      onNegativeClick: () => {
        void closeTab(path, true);
      },
    });
    return;
  }
  tab.model?.dispose();
  // shallowRef：须整体替换数组以触发重新渲染
  tabs.value = tabs.value.filter((t) => t.path !== path);
  if (activeTab.value === path) {
    const next = tabs.value[Math.max(0, idx - 1)];
    activeTab.value = next?.path ?? '';
    if (next) showTab(next.path);
  }
}

/** 防抖保存（FR-02-09 自动同步） */
const saveTimers = new Map<string, ReturnType<typeof setTimeout>>();
function scheduleSave(path: string) {
  const timer = saveTimers.get(path);
  if (timer) clearTimeout(timer);
  saveTimers.set(
    path,
    setTimeout(() => {
      void saveTab(path, false);
      saveTimers.delete(path);
    }, 800),
  );
}

function saveTab(path: string, explicit: boolean): Promise<boolean> {
  const previous = saveChains.get(path) ?? Promise.resolve(true);
  const task = previous
    .catch(() => false)
    .then(() => performSave(path, explicit));
  saveChains.set(path, task);
  void task.then(() => {
    if (saveChains.get(path) === task) saveChains.delete(path);
  });
  return task;
}

async function performSave(path: string, explicit: boolean): Promise<boolean> {
  if (isPracticeReview.value) return false;
  const tab = findTab(path);
  if (!tab?.model || (!tab.dirty && !explicit)) return !tab?.dirty;
  const content = tab.model.getValue();
  const revision = tab.revision;
  const expectedUpdatedAt = tab.serverUpdatedAt;
  tab.saving = true;
  try {
    const result = await workspaceApi.writeFile(workspaceId.value, {
      content,
      dir: false,
      expectedUpdatedAt: expectedUpdatedAt || undefined,
      overwrite: true,
      path,
    });
    tab.serverUpdatedAt = result.updatedAt;
    tab.savedRevision = revision;
    tab.dirty = tab.revision !== revision;
    tab.conflict = false;
    tab.offline = false;
    offlineQueue = loadOffline();
    delete offlineQueue[path];
    saveOffline(offlineQueue);
    if (explicit) message.success(`已保存 ${path}`);
    schedulePreviewReload();
    if (tab.dirty) scheduleSave(path);
    return !tab.dirty;
  } catch (error: any) {
    tab.dirty = true;
    if (error?.code === 40900) {
      tab.conflict = true;
      tab.offline = false;
      message.warning(`${path} 已在其他页面更新，本地修改已保留，请重新加载文件后再保存`);
      return false;
    }
    if (error?.code && error.code < 50000) {
      tab.offline = false;
      if (explicit) message.error(`保存失败：${error.message ?? '请求被拒绝'}`);
      return false;
    }
    tab.offline = true;
    offlineQueue = loadOffline();
    offlineQueue[path] = { content, expectedUpdatedAt };
    saveOffline(offlineQueue);
    if (explicit) {
      message.warning('保存失败，已暂存本地；网络恢复后将自动重试');
    }
    return false;
  } finally {
    tab.saving = false;
  }
}

function loadOffline(): Record<string, OfflineEntry> {
  try {
    const parsed = JSON.parse(localStorage.getItem(OFFLINE_KEY.value) ?? '{}');
    if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) return {};
    return Object.fromEntries(Object.entries(parsed).flatMap(([path, value]) => {
      if (typeof value === 'string') {
        return [[path, { content: value, expectedUpdatedAt: '' }]];
      }
      if (value && typeof value === 'object'
        && typeof (value as OfflineEntry).content === 'string'
        && typeof (value as OfflineEntry).expectedUpdatedAt === 'string') {
        return [[path, value as OfflineEntry]];
      }
      return [];
    }));
  } catch {
    return {};
  }
}

function saveOffline(queue: Record<string, OfflineEntry>) {
  try {
    localStorage.setItem(OFFLINE_KEY.value, JSON.stringify(queue));
  } catch {
    message.warning('本地离线暂存空间不足，请保持页面开启并尽快恢复网络');
  }
}

/** 网络恢复：按路径串行重放，绝不用旧暂存内容覆盖更新的编辑模型。 */
function flushOfflineQueue(): Promise<void> {
  if (offlineFlush) return offlineFlush;
  offlineFlush = replayOfflineQueue().finally(() => {
    offlineFlush = null;
  });
  return offlineFlush;
}

async function replayOfflineQueue() {
  if (isPracticeReview.value) return;
  offlineQueue = loadOffline();
  let saved = 0;
  for (const [path, entry] of Object.entries(offlineQueue)) {
    const tab = findTab(path);
    if (tab?.model && tab.model.getValue() !== entry.content) {
      delete offlineQueue[path];
      scheduleSave(path);
      continue;
    }
    try {
      const result = await workspaceApi.writeFile(workspaceId.value, {
        content: entry.content,
        dir: false,
        expectedUpdatedAt: entry.expectedUpdatedAt || undefined,
        overwrite: true,
        path,
      });
      delete offlineQueue[path];
      saved += 1;
      if (tab?.model && tab.model.getValue() === entry.content) {
        tab.serverUpdatedAt = result.updatedAt;
        tab.savedRevision = tab.revision;
        tab.dirty = false;
        tab.conflict = false;
        tab.offline = false;
      }
    } catch (error: any) {
      if (error?.code === 40900 && tab) {
        tab.conflict = true;
        tab.offline = false;
      }
      break;
    }
  }
  saveOffline(offlineQueue);
  if (saved > 0) message.success(`网络已恢复，已保存 ${saved} 个文件`);
}

async function flushAllTabs(): Promise<boolean> {
  for (const timer of saveTimers.values()) clearTimeout(timer);
  saveTimers.clear();
  for (const tab of tabs.value) {
    if (tab.dirty && !(await saveTab(tab.path, true))) return false;
  }
  return true;
}

function onBeforeUnload(event: BeforeUnloadEvent) {
  if (tabs.value.some((tab) => tab.dirty)) {
    event.preventDefault();
    event.returnValue = '';
  }
}

// ===================== 预览 =====================
const previewTimer = ref<ReturnType<typeof setTimeout> | null>(null);
function schedulePreviewReload() {
  if (previewTimer.value) clearTimeout(previewTimer.value);
  previewTimer.value = setTimeout(() => {
    previewKey.value += 1;
  }, 1200);
}

/**
 * 预览地址：默认预览工作区根目录（后端回退根 index.html）；
 * 当当前打开的是 html 文件时，直接预览该文件本身，使子目录下的
 * index.html（如 static-site/doudou/index.html）也能正确渲染，
 * 其相对资源仍按该文件所在目录解析。
 */
const previewBaseUrl = computed(() => {
  const base = previewInfo.value?.url ?? '';
  if (!base) return '';
  const path = activeTab.value;
  if (!path || !/\.html?$/i.test(path)) return base;
  const dir = base.endsWith('/') ? base : `${base}/`;
  return dir + path.split('/').map((seg) => encodeURIComponent(seg)).join('/');
});

const previewSrc = computed(() => {
  const url = previewBaseUrl.value;
  if (!url) return '';
  // iframe src 指向独立源（预览子域 / 独立端口），由后端下发
  if (previewKey.value <= 1) return url;
  return `${url}${url.includes('?') ? '&' : '?'}t=${previewKey.value}`;
});

function reloadPreview() {
  previewKey.value += 1;
}

/** 在浏览器新标签页打开独立源预览：便于调试、验证与复制链接分享。 */
function openPreviewInBrowser() {
  const url = previewBaseUrl.value;
  if (!url) {
    message.warning('预览尚未就绪，请稍后重试');
    return;
  }
  window.open(url, '_blank', 'noopener,noreferrer');
}

/** 发布项目到本地 nginx 发布目录（优先 dist 构建产物，否则源目录）。 */
async function handlePublish() {
  if (publishLoading.value) return;
  publishLoading.value = true;
  try {
    const result = await workspaceApi.publish(workspaceId.value);
    publishResult.value = result;
    publishShow.value = true;
    message.success(`发布成功：${result.fileCount} 个文件`);
  } catch {
    // 错误提示由 request 拦截器统一处理
  } finally {
    publishLoading.value = false;
  }
}

function copyPublishUrl() {
  const url = publishResult.value?.url;
  if (!url) return;
  navigator.clipboard?.writeText(url).then(
    () => message.success('发布链接已复制'),
    () => message.warning('复制失败，请手动选择链接复制'),
  );
}

function openPublishSite() {
  const url = publishResult.value?.url;
  if (url) window.open(url, '_blank', 'noopener,noreferrer');
}

// ===================== 命令栏（FR-03-06） =====================
const commandPalette = ref(false);
const commandKeyword = ref('');

/** Sprint 3：快照面板；Sprint 4：提交作业对话框 */
const snapshotPanelShow = ref(false);
const submitDialogShow = ref(false);
const helpDialogShow = ref(false);
/** 手动命名快照弹窗（FR-04-02） */
const manualSnapshotModal = ref(false);
const manualSnapshotLabel = ref('');
const manualSnapshotSaving = ref(false);

const commands = [
  { key: 'snapshot-panel', label: '快照时间轴', hint: '查看全部快照、对比与回滚' },
  { key: 'snapshot', label: '保存快照', hint: '为当前工作区创建命名快照' },
  { key: 'submit', label: '提交作业', hint: 'Git commit + 归档 + 推送课程仓库' },
  { key: 'export', label: '导出项目 zip', hint: '下载工作区压缩包（FR-03-08）' },
  { key: 'import', label: '导入项目 zip', hint: '从压缩包恢复项目（FR-03-08）' },
  { key: 'help', label: '一键求助', hint: 'Ctrl+K → H · Sprint 5 开放' },
  { key: 'comments', label: '查看批注', hint: 'Ctrl+K → C · Sprint 5 开放' },
  { key: 'reload', label: '刷新预览', hint: '立即重新加载预览 iframe' },
  { key: 'newfile', label: '新建文件', hint: '在工作区根目录新建文件' },
];

const filteredCommands = computed(() =>
  commands.filter((c) => c.label.includes(commandKeyword.value.trim())),
);

function openPalette() {
  if (isPracticeReview.value) return;
  commandKeyword.value = '';
  commandPalette.value = true;
}

/** 手动命名快照（FR-04-02）。 */
async function createManualSnapshot() {
  const label = manualSnapshotLabel.value.trim();
  if (!label) {
    message.error('请输入快照名称，例如「调通列表渲染前」');
    return;
  }
  manualSnapshotSaving.value = true;
  try {
    const result = await snapshotApi.create(workspaceId.value, label);
    manualSnapshotModal.value = false;
    manualSnapshotLabel.value = '';
    if (result.trimmed?.length > 0) {
      message.warning(`快照已保存（归档按规则裁剪了 ${result.trimmed.length} 项）`);
    } else {
      message.success(`快照已保存：${label}（${result.snapshot.gitCommit?.slice(0, 7)}）`);
    }
  } catch {
    // 拦截器统一提示
  } finally {
    manualSnapshotSaving.value = false;
  }
}

/** 导入 zip（FR-03-08）。 */
const importInput = ref<HTMLInputElement | null>(null);
function pickImportFile() {
  importInput.value?.click();
}
async function onImportFile(event: Event) {
  const input = event.target as HTMLInputElement;
  const file = input.files?.[0];
  input.value = '';
  if (!file) return;
  const form = new FormData();
  form.append('file', file);
  try {
    const count = await workspaceApi.importZip(workspaceId.value, form, false);
    await reloadTree();
    message.success(`导入完成：${count} 个文件`);
  } catch {
    // 拦截器统一提示（如已存在同名文件 → 建议覆盖导入）
  }
}
async function runCommand(key: string) {
  commandPalette.value = false;
  switch (key) {
    case 'snapshot-panel': {
      snapshotPanelShow.value = true;
      break;
    }
    case 'snapshot': {
      manualSnapshotModal.value = true;
      break;
    }
    case 'submit': {
      submitDialogShow.value = true;
      break;
    }
    case 'export': {
      // 直接下载（浏览器处理认证 Cookie 不适用 → 用 fetch + blob 携带 Bearer）
      try {
        const resp = await fetch(`/api/v1/workspaces/${workspaceId.value}/export`, {
          headers: { Authorization: `Bearer ${useAccessStore().accessToken ?? ''}` },
        });
        if (!resp.ok) throw new Error(`HTTP ${resp.status}`);
        const blob = await resp.blob();
        const a = document.createElement('a');
        a.href = URL.createObjectURL(blob);
        a.download = `${workspace.value?.namespace ?? 'workspace'}-export.zip`;
        a.click();
        URL.revokeObjectURL(a.href);
        message.success('项目导出成功');
      } catch {
        message.error('导出失败');
      }
      break;
    }
    case 'import': {
      pickImportFile();
      break;
    }
    case 'help': {
      helpDialogShow.value = true;
      break;
    }
    case 'comments': {
      // 查看批注：跳转本人求助单列表（教师批注在分享页与工单内）
      message.info('教师会在你的求助分享页或工单中添加批注；批注会通过站内消息提醒你');
      break;
    }
    case 'reload': {
      reloadPreview();
      break;
    }
    case 'newfile': {
      promptNewFile();
      break;
    }
    // no default
  }
}

// ===================== 新建 / 删除 =====================
const newFileModal = ref(false);
const newFilePath = ref('');
const newFileDir = ref(false);

function promptNewFile(dir = false) {
  if (isPracticeReview.value) return;
  newFilePath.value = '';
  newFileDir.value = dir;
  newFileModal.value = true;
}

async function createNewFile() {
  const path = newFilePath.value.trim();
  if (!path) {
    message.error('请输入文件名');
    return;
  }
  try {
    if (newFileDir.value) {
      await workspaceApi.mkdir(workspaceId.value, path);
    } else {
      await workspaceApi.writeFile(workspaceId.value, {
        content: '',
        dir: false,
        overwrite: false,
        path,
      });
      await openFile(path);
    }
    newFileModal.value = false;
    await reloadTree();
    message.success(`${newFileDir.value ? '目录' : '文件'}已创建：${path}`);
  } catch {
    // 拦截器统一提示（如文件已存在）
  }
}

const contextMenuPath = ref<string | null>(null);

function closeContextMenu() {
  contextMenuPath.value = null;
}

function onNodeAction(node: FlatNode, key: string) {
  if (isPracticeReview.value) return;
  if (key === 'delete') {
    dialog.warning({
      title: '删除',
      content: `确定删除「${node.path}」？目录会连同内容一起删除。`,
      positiveText: '删除',
      negativeText: '取消',
      onPositiveClick: async () => {
        await workspaceApi.deleteFile(workspaceId.value, node.path);
        await closeTab(node.path, true);
        await reloadTree();
        message.success('已删除');
      },
    });
  }
}

async function reloadTree() {
  tree.value = await workspaceApi.tree(workspaceId.value);
}

/**
 * 幂等播种活动模板。refreshAndOpen=false 用于初次加载（随后统一拉取树并选默认文件）；
 * true 用于用户在下拉里切换模板，需要立刻刷新树并打开入口文件。
 */
async function applyTaskTemplate(
  target: TaskTemplateTarget,
  refreshAndOpen: boolean,
) {
  try {
    const updated = await workspaceApi.applyTaskTemplate(
      workspaceId.value,
      target.ownerType,
      target.ownerId,
    );
    workspace.value = updated;
    const entry = updated.entryPath ?? null;
    // 后端无模板时会回退课程模板 entryPath，此时不应把下拉标记为已选活动模板
    const applied = !!entry && entry !== courseEntryPath.value;
    activeTemplateEntryPath.value = applied ? entry : null;
    selectedTemplateKey.value = applied ? templateKey(target) : null;
    if (refreshAndOpen) {
      await reloadTree();
      // code-server 模式下编辑器在 iframe 内，无需在本地 Monaco 打开标签
      if (!useCodeServer.value && activeTemplateEntryPath.value) {
        if (collectFilePaths(tree.value).includes(activeTemplateEntryPath.value)) {
          await openFile(activeTemplateEntryPath.value);
        } else {
          message.warning('模板入口文件不存在，已保留当前打开的文件');
        }
      }
    }
  } catch {
    // 错误提示由请求拦截器统一处理
  }
}

/** 课程下有启用模板的作业 / 练习，供顶部下拉切换 */
async function loadAvailableTemplates() {
  const courseId = workspace.value?.courseId ?? 0;
  availableTemplates.value = [];
  if (!courseId || isPracticeReview.value) return;
  templatesLoading.value = true;
  try {
    availableTemplates.value = await taskTemplateApi.available(courseId);
  } catch {
    // 错误提示由请求拦截器统一处理
  } finally {
    templatesLoading.value = false;
  }
}

async function onTemplateChange(key: string) {
  if (key === NO_TEMPLATE_KEY) {
    selectedTemplateKey.value = null;
    activeTemplateEntryPath.value = null;
    // 排除已播种的活动模板子目录，避免回退到 filePaths[0] 时又打开活动模板文件
    const initialFile = resolveInitialFilePath(
      collectFilePaths(tree.value),
      courseEntryPath.value,
      null,
      ['assignments/a', 'practices/q'],
    );
    if (initialFile && !useCodeServer.value) await openFile(initialFile);
    return;
  }
  const [ownerTypeValue, ownerIdValue] = key.split(':');
  const ownerId = Number(ownerIdValue);
  if (
    (ownerTypeValue !== 'ASSIGNMENT' && ownerTypeValue !== 'QUESTION') ||
    !ownerId
  ) {
    return;
  }
  await applyTaskTemplate({ ownerType: ownerTypeValue, ownerId }, true);
}

/** 快照回滚后：重载文件树与当前标签内容（FR-04-05） */
async function onRolledBack() {
  await reloadTree();
  // 当前打开的标签需要重新拉取服务端内容
  const paths = tabs.value.map((t) => t.path);
  for (const path of paths) {
    const tab = findTab(path);
    if (!tab) continue;
    try {
      const file = await workspaceApi.readFile(workspaceId.value, path);
      tab.applyingServer = true;
      try {
        tab.model?.setValue(file.content);
      } finally {
        tab.applyingServer = false;
      }
      tab.dirty = false;
      tab.revision += 1;
      tab.savedRevision = tab.revision;
      tab.conflict = false;
      tab.offline = false;
      tab.serverUpdatedAt = file.updatedAt;
    } catch {
      // 文件可能已被回滚删除 → 关闭该标签
      await closeTab(path, true);
    }
  }
  reloadPreview();
  message.info('工作区已恢复到所选快照');
}

// ===================== 生命周期 =====================
function onKeydown(e: KeyboardEvent) {
  if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'k') {
    e.preventDefault();
    openPalette();
  }
  if (e.key === 'Escape' && commandPalette.value) {
    commandPalette.value = false;
  }
}

// ===================== 容器化 IDE（code-server） =====================
/** 心跳续期：工作台可见时按后端下发间隔续期，避免课堂中途被闲置回收。 */
function startIdeHeartbeat() {
  stopIdeHeartbeat();
  if (!useCodeServer.value || !ideInfo.value?.url) return;
  const seconds = Math.max(60, ideInfo.value.heartbeatSeconds || 300);
  ideHeartbeatTimer = setInterval(() => {
    if (document.visibilityState !== 'visible') return;
    void workspaceApi.ideHeartbeat(workspaceId.value).catch(() => {
      // 心跳失败不打断编辑；容器若已被回收，刷新 IDE 会重新申请
    });
  }, seconds * 1000);
}

function stopIdeHeartbeat() {
  if (ideHeartbeatTimer) {
    clearInterval(ideHeartbeatTimer);
    ideHeartbeatTimer = null;
  }
}

/** 释放当前工作区容器（离开工作台时调用，尽快腾出「实际并发」配额）。 */
async function releaseIde() {
  stopIdeHeartbeat();
  const id = ideWorkspaceId;
  ideWorkspaceId = null;
  ideInfo.value = null;
  if (!id) return;
  try {
    const token = useAccessStore().accessToken ?? '';
    // keepalive：组件卸载后请求仍可发出
    await fetch(`/api/v1/workspaces/${id}/ide/release`, {
      headers: token ? { Authorization: `Bearer ${token}` } : {},
      keepalive: true,
      method: 'POST',
    });
  } catch {
    // 释放失败由 20 分钟闲置回收兜底
  }
}

/** 重新申请并加载 code-server（令牌过期 / 容器被回收后使用）。 */
async function reloadIde() {
  try {
    ideInfo.value = await workspaceApi.ide(workspaceId.value);
    ideWorkspaceId = workspaceId.value;
    ideFrameKey.value += 1;
    startIdeHeartbeat();
  } catch {
    // 错误提示已由请求拦截器统一展示
  }
}

/** 在新标签页打开 code-server（不受工作台布局限制，便于全屏调试）。 */
function openIdeInBrowser() {
  if (ideInfo.value?.url) window.open(ideInfo.value.url, '_blank', 'noopener');
}

/**
 * 工作区整体换装：/workspace/1 与 /workspace/2 是同一条路由记录，两个工作台标签
 * 直接切换时 Vue Router 复用同一组件实例（onMounted 不重触发），必须在此
 * 清空旧工作区的全部状态（模型/标签/计时器/预览/暂存队列）并按新参数重载。
 */
async function resetAndLoad() {
  // 释放旧工作区的 code-server 容器
  await releaseIde();
  ideFrameKey.value += 1;
  // 清理旧工作区的自动保存与预览刷新计时器
  for (const timer of saveTimers.values()) clearTimeout(timer);
  saveTimers.clear();
  saveChains.clear();
  if (previewTimer.value) clearTimeout(previewTimer.value);
  // 销毁旧 Monaco 模型与标签页（URI 按 workspaceId 区分，销毁后可安全重建）
  for (const tab of tabs.value) {
    tab.model?.dispose();
  }
  tabs.value = [];
  activeTab.value = '';
  // 布局可能在 Monaco / code-server 间切换，旧的编辑器 DOM 已失效，直接销毁重建
  editor?.dispose();
  editor = null;
  workspace.value = null;
  previewInfo.value = null;
  previewKey.value += 1;
  offlineQueue = {};
  await loadWorkspaceData();
  if (!useCodeServer.value) {
    await nextTick();
    await initEditor();
  }
  offlineQueue = loadOffline();
  if (Object.keys(offlineQueue).length > 0 && navigator.onLine) {
    void flushOfflineQueue();
  }
}

onMounted(async () => {
  window.addEventListener('keydown', onKeydown);
  window.addEventListener('online', flushOfflineQueue);
  window.addEventListener('beforeunload', onBeforeUnload);
  // 从「我的课程 → 进入实验」新标签页打开时只带 courseId：先创建/定位工作区，
  // 再静默同步地址栏（replaceState 不触发路由 watch，避免重复加载）。
  if (!workspaceId.value) {
    const courseId = Number(route.query.courseId);
    if (courseId > 0) {
      try {
        const ws = await workspaceApi.createWorkspace(courseId);
        workspaceId.value = ws.id;
        // 保留活动模板相关参数：刷新后仍能重新播种并定位到对应模板入口
        const query: Record<string, string> = {};
        for (const key of ['fullscreen', 'questionId', 'recordId', 'assignmentId']) {
          const value = route.query[key];
          if (value !== undefined) query[key] = String(value);
        }
        const resolved = router.resolve({
          name: 'WorkspacePage',
          params: { workspaceId: ws.id },
          query,
        }).href;
        window.history.replaceState(window.history.state, '', resolved);
      } catch {
        // 错误提示由请求拦截器统一处理
        loading.value = false;
        return;
      }
    }
  }
  await resetAndLoad();
  if (isPracticeMode.value && practiceQuestionId.value) {
    await openQuestionDrawer();
    questionDrawerShow.value = false;
  }
});

onBeforeUnmount(() => {
  window.removeEventListener('keydown', onKeydown);
  window.removeEventListener('online', flushOfflineQueue);
  window.removeEventListener('beforeunload', onBeforeUnload);
  for (const timer of saveTimers.values()) clearTimeout(timer);
  saveTimers.clear();
  void flushAllTabs();
  void releaseIde();
  if (previewTimer.value) clearTimeout(previewTimer.value);
  for (const tab of tabs.value) {
    tab.model?.dispose();
  }
  editor?.dispose();
  editor = null;
});

onBeforeRouteLeave(async () => flushAllTabs());

watch(activeTab, (val) => showTab(val));

// 不同课程的工作台标签间切换：路由参数变化（同组件实例复用）→ 整体换装，
// 保证 c{课程}-u{用户} 命名空间的数据严格隔离（FR-02-02）
watch(
  () => route.params.workspaceId,
  async (newId, oldId) => {
    if (route.name !== 'WorkspacePage' || !newId || newId === oldId) {
      return;
    }
    if (!(await flushAllTabs())) {
      message.error('当前工作区仍有未保存文件，已取消切换');
      return;
    }
    workspaceId.value = Number(newId);
    await resetAndLoad();
    message.info(`已切换到工作区 ${workspace.value?.namespace ?? newId}`);
  },
);
</script>

<template>
  <div
    class="flex h-full flex-col bg-gray-50 dark:bg-gray-900"
    :class="{ 'overflow-hidden': isFullscreen }"
    :style="
      isFullscreen ? { position: 'fixed', inset: '0', zIndex: 900 } : undefined
    "
  >
    <!-- 命令栏顶栏（FR-03-06） -->
    <div
      class="flex items-center gap-2 border-b border-gray-200 bg-white px-4 py-2 dark:border-gray-700 dark:bg-gray-800"
    >
      <template v-if="isPracticeMode">
        <NButton size="small" @click="openQuestionDrawer">题目内容</NButton>
        <NButton
          v-if="!isPracticeReview"
          size="small"
          type="primary"
          :loading="practiceSubmitting"
          @click="submitPractice"
        >
          提交并关闭
        </NButton>
        <NTag v-else size="small" :bordered="false">提交代码回看</NTag>
      </template>
      <template v-else>
        <!-- 左侧操作图标组（原「操作」下拉）：图标 + hover 文字提示 -->
        <NTooltip trigger="hover">
          <template #trigger>
            <NButton size="small" circle quaternary @click="runCommand('snapshot')">
              <NIcon :size="16"><SaveIcon /></NIcon>
            </NButton>
          </template>
          保存命名快照
        </NTooltip>
        <NTooltip trigger="hover">
          <template #trigger>
            <NButton size="small" circle quaternary @click="runCommand('export')">
              <NIcon :size="16"><ExportIcon /></NIcon>
            </NButton>
          </template>
          导出项目 zip
        </NTooltip>
        <NTooltip trigger="hover">
          <template #trigger>
            <NButton size="small" circle quaternary @click="runCommand('import')">
              <NIcon :size="16"><UploadIcon /></NIcon>
            </NButton>
          </template>
          导入项目 zip
        </NTooltip>
        <NTooltip trigger="hover">
          <template #trigger>
            <NButton size="small" circle quaternary @click="runCommand('comments')">
              <NIcon :size="16"><MessageIcon /></NIcon>
            </NButton>
          </template>
          查看批注
        </NTooltip>
        <NTooltip trigger="hover">
          <template #trigger>
            <NButton size="small" circle quaternary @click="openPalette">
              <NIcon :size="16"><CommandIcon /></NIcon>
            </NButton>
          </template>
          命令栏 (Ctrl+K)
        </NTooltip>
        <!-- 主操作图标 -->
        <NTooltip trigger="hover">
          <template #trigger>
            <NButton
              size="small"
              circle
              quaternary
              type="primary"
              @click="snapshotPanelShow = true"
            >
              <NIcon :size="16"><HistoryIcon /></NIcon>
            </NButton>
          </template>
          快照时间轴
        </NTooltip>
        <NTooltip trigger="hover">
          <template #trigger>
            <NButton
              size="small"
              circle
              quaternary
              type="success"
              :loading="publishLoading"
              @click="handlePublish"
            >
              <NIcon :size="16"><RocketIcon /></NIcon>
            </NButton>
          </template>
          发布
        </NTooltip>
        <NTooltip trigger="hover">
          <template #trigger>
            <NButton
              size="small"
              circle
              quaternary
              type="primary"
              @click="submitDialogShow = true"
            >
              <NIcon :size="16"><SendIcon /></NIcon>
            </NButton>
          </template>
          提交作业
        </NTooltip>
        <NTooltip trigger="hover">
          <template #trigger>
            <NButton
              size="small"
              circle
              quaternary
              type="primary"
              @click="helpDialogShow = true"
            >
              <NIcon :size="16"><HelpIcon /></NIcon>
            </NButton>
          </template>
          一键求助
        </NTooltip>
      </template>
      <NSelect
        v-if="workspace && !isPracticeReview"
        v-model:value="selectedTemplateKey"
        :options="templateOptions"
        :loading="templatesLoading"
        size="small"
        placeholder="课程活动模板"
        style="width: 240px"
        @update:value="onTemplateChange"
      />
      <NTag v-if="workspace" size="small" :bordered="false">
        {{ workspace.namespace }}
      </NTag>
      <div class="ml-auto text-xs text-gray-400">
        自动保存开启 · 断网暂存 {{ Object.keys(offlineQueue).length }} 项
      </div>
      <!-- 隐藏的导入文件选择器（FR-03-08） -->
      <input
        ref="importInput"
        type="file"
        accept=".zip"
        class="hidden"
        @change="onImportFile"
      />
    </div>

    <NSplit v-if="!useCodeServer" class="min-h-0 flex-1" :default-size="0.2" :min="0.12" :max="0.4">
      <template #1>
        <!-- 文件树 -->
        <div class="h-full overflow-auto border-r border-gray-200 bg-white p-2 dark:border-gray-700 dark:bg-gray-800">
          <div class="mb-2 flex items-center justify-between px-1">
            <span class="text-xs font-semibold text-gray-500">文件</span>
            <div v-if="!isPracticeReview" class="flex gap-1">
              <NButton size="tiny" quaternary @click="promptNewFile(false)">+文件</NButton>
              <NButton size="tiny" quaternary @click="promptNewFile(true)">+目录</NButton>
            </div>
          </div>
          <template v-if="flatTree">
            <TreeNodeItem
              v-for="child in flatTree.children"
              :key="child.path"
              :depth="0"
              :node="child"
            />
            <NEmpty
              v-if="flatTree.children.length === 0"
              size="small"
              description="空工作区"
              class="mt-6"
            />
          </template>
        </div>
      </template>

      <template #2>
        <NSplit :default-size="0.62" :min="0.3" :max="0.85">
          <template #1>
            <!-- 编辑区 -->
            <div class="flex h-full min-w-0 flex-col">
              <div class="flex items-center gap-1 overflow-x-auto border-b border-gray-200 bg-gray-100 px-1 dark:border-gray-700 dark:bg-gray-900">
                <div
                  v-for="tab in tabs"
                  :key="tab.path"
                  class="flex cursor-pointer items-center gap-1 whitespace-nowrap rounded-t px-3 py-1.5 text-sm"
                  :class="activeTab === tab.path
                    ? 'bg-white font-medium dark:bg-gray-800'
                    : 'text-gray-500'"
                  @click="activeTab = tab.path"
                >
                  <span>{{ tab.path.split('/').pop() }}</span>
                  <span v-if="tab.dirty" class="text-orange-500">●</span>
                  <NTag
                    v-if="tab.saving"
                    size="tiny"
                    :bordered="false"
                    class="ml-1"
                  >
                    保存中
                  </NTag>
                  <NTag
                    v-if="tab.conflict"
                    type="warning"
                    size="tiny"
                    :bordered="false"
                    class="ml-1"
                  >
                    版本冲突
                  </NTag>
                  <NTag
                    v-else-if="tab.offline"
                    type="info"
                    size="tiny"
                    :bordered="false"
                    class="ml-1"
                  >
                    已离线暂存
                  </NTag>
                  <span
                    class="ml-1 text-gray-400 hover:text-red-500"
                    @click.stop="closeTab(tab.path)"
                  >×</span>
                </div>
              </div>
              <div ref="editorHost" class="min-h-0 flex-1" />
              <div
                class="border-t border-gray-200 bg-white px-3 py-1 text-xs text-gray-400 dark:border-gray-700 dark:bg-gray-800"
              >
                {{ isPracticeReview ? '只读回看 · 展示提交时的代码快照' : 'Ctrl+S 保存 · 修改自动同步（防抖 800ms）· 命令栏 Ctrl+K' }}
              </div>
            </div>
          </template>

          <template #2>
            <!-- 预览区（独立源 iframe，FR-02-06） -->
            <div class="flex h-full flex-col border-l border-gray-200 dark:border-gray-700">
              <div
                class="flex items-center justify-between border-b border-gray-200 bg-gray-100 px-3 py-1.5 text-xs dark:border-gray-700 dark:bg-gray-900"
              >
                <span class="font-medium text-gray-500">预览（独立源沙箱）</span>
                <div class="flex gap-1">
                  <NButton size="tiny" quaternary @click="openPreviewInBrowser">
                    ↗ 在浏览器打开
                  </NButton>
                  <NButton size="tiny" quaternary @click="reloadPreview">↻ 刷新</NButton>
                </div>
              </div>
              <iframe
                v-if="previewSrc"
                :key="previewKey"
                :src="previewSrc"
                class="h-full w-full bg-white"
                :sandbox="previewInfo?.sandbox ?? 'allow-scripts allow-forms allow-modals allow-popups'"
                referrerpolicy="no-referrer"
                title="工作区预览"
              />
              <div v-else class="flex h-full items-center justify-center">
                <NSpin size="small" />
              </div>
            </div>
          </template>
        </NSplit>
      </template>
    </NSplit>

    <!-- 容器化 IDE（code-server）：主编辑区交给 iframe，右侧预览保留 -->
    <NSplit v-else class="min-h-0 flex-1" :default-size="0.68" :min="0.3" :max="0.9">
      <template #1>
        <div class="flex h-full min-w-0 flex-col">
          <div
            class="flex items-center justify-between border-b border-gray-200 bg-gray-100 px-3 py-1.5 text-xs dark:border-gray-700 dark:bg-gray-900"
          >
            <span class="font-medium text-gray-500">
              容器化 IDE（code-server）· {{ workspace?.namespace }}
            </span>
            <div class="flex items-center gap-1">
              <NButton size="tiny" quaternary @click="openIdeInBrowser">↗ 新标签打开</NButton>
              <NButton size="tiny" quaternary @click="reloadIde">↻ 重新加载</NButton>
            </div>
          </div>
          <iframe
            v-if="ideInfo?.url"
            :key="ideFrameKey"
            :src="ideInfo.url"
            class="min-h-0 w-full flex-1 border-0 bg-white"
            allow="clipboard-read; clipboard-write; fullscreen"
            title="code-server"
          />
          <div v-else class="flex h-full flex-col items-center justify-center gap-3 text-sm text-gray-500">
            <NSpin size="medium" />
            <div>正在为你启动开发环境…</div>
            <div class="text-xs text-gray-400">
              首次进入需启动容器（约 10–30 秒）；同一工作区在闲置回收前会直接复用。
            </div>
          </div>
        </div>
      </template>

      <template #2>
        <!-- 预览区（独立源 iframe，FR-02-06） -->
        <div class="flex h-full flex-col border-l border-gray-200 dark:border-gray-700">
          <div
            class="flex items-center justify-between border-b border-gray-200 bg-gray-100 px-3 py-1.5 text-xs dark:border-gray-700 dark:bg-gray-900"
          >
            <span class="font-medium text-gray-500">预览（独立源沙箱）</span>
            <div class="flex gap-1">
              <NButton size="tiny" quaternary @click="openPreviewInBrowser">
                ↗ 在浏览器打开
              </NButton>
              <NButton size="tiny" quaternary @click="reloadPreview">↻ 刷新</NButton>
            </div>
          </div>
          <iframe
            v-if="previewSrc"
            :key="previewKey"
            :src="previewSrc"
            class="h-full w-full bg-white"
            :sandbox="previewInfo?.sandbox ?? 'allow-scripts allow-forms allow-modals allow-popups'"
            referrerpolicy="no-referrer"
            title="工作区预览"
          />
          <div v-else class="flex h-full items-center justify-center">
            <NSpin size="small" />
          </div>
        </div>
      </template>
    </NSplit>

    <NDrawer v-model:show="questionDrawerShow" :width="480" placement="right">
      <n-drawer-content title="题目内容" :native-scrollbar="true">
        <n-spin :show="questionLoading">
          <n-empty v-if="!questionLoading && !practiceQuestion" description="未找到题目内容" />
          <template v-else-if="practiceQuestion">
            <h3 class="mb-3 text-base font-medium">
              {{ practiceQuestion.name || practiceQuestion.title }}
            </h3>
            <p class="whitespace-pre-wrap text-sm leading-6 text-gray-600 dark:text-gray-300">
              {{ practiceQuestion.title }}
            </p>
            <div class="mt-4 flex flex-wrap gap-2 text-xs text-gray-400">
              <n-tag size="small">分值 {{ practiceQuestion.score ?? '—' }}</n-tag>
              <n-tag size="small">建议时长 {{ practiceQuestion.suggestedDuration ?? '—' }} 分钟</n-tag>
              <n-tag v-if="practiceQuestion.chapterName" size="small">
                {{ practiceQuestion.chapterName }}
              </n-tag>
            </div>
          </template>
        </n-spin>
      </n-drawer-content>
    </NDrawer>

    <!-- 发布结果 -->
    <NModal
      v-model:show="publishShow"
      preset="card"
      title="发布成功"
      style="width: 560px"
    >
      <div class="space-y-3 text-sm">
        <div class="text-gray-500">
          已发布 {{ publishResult?.fileCount }} 个文件（{{
            publishResult?.source === 'dist' ? 'dist 构建产物' : '项目源目录'
          }}，{{ ((publishResult?.sizeBytes ?? 0) / 1024).toFixed(1) }} KB）
        </div>
        <NInput :value="publishResult?.url" readonly />
        <div class="text-xs text-gray-400">
          发布地址为独立源，可直接分享访问；再次发布将覆盖该地址内容。
        </div>
      </div>
      <template #footer>
        <div class="flex justify-end gap-2">
          <NButton @click="publishShow = false">关闭</NButton>
          <NButton @click="copyPublishUrl">复制链接</NButton>
          <NButton type="primary" @click="openPublishSite">打开站点</NButton>
        </div>
      </template>
    </NModal>

    <!-- 命令面板（Ctrl+K） -->
    <NModal
      v-model:show="commandPalette"
      preset="card"
      title="命令栏"
      style="width: 420px"
    >
      <NInput
        v-model:value="commandKeyword"
        autofocus
        placeholder="输入命令：保存快照 / 提交作业 / 一键求助 / 查看批注…"
        @keydown.enter="filteredCommands[0] && runCommand(filteredCommands[0].key)"
      />
      <div class="mt-2 max-h-64 overflow-auto">
        <div
          v-for="cmd in filteredCommands"
          :key="cmd.key"
          class="cursor-pointer rounded px-3 py-2 text-sm hover:bg-gray-100 dark:hover:bg-gray-700"
          @click="runCommand(cmd.key)"
        >
          <div>{{ cmd.label }}</div>
          <div class="text-xs text-gray-400">{{ cmd.hint }}</div>
        </div>
        <NEmpty v-if="filteredCommands.length === 0" size="small" description="无匹配命令" />
      </div>
    </NModal>

    <!-- 新建文件/目录 -->
    <NModal
      v-model:show="newFileModal"
      preset="card"
      :title="newFileDir ? '新建目录' : '新建文件'"
      style="width: 420px"
    >
      <NInput
        v-model:value="newFilePath"
        autofocus
        :placeholder="newFileDir ? '如 css 或 assets/images' : '如 index.html / js/main.js'"
        @keydown.enter="createNewFile"
      />
      <div class="mt-1 text-xs text-gray-400">
        相对工作区根目录；禁止 .. 上级目录与隐藏文件（AC-09）
      </div>
      <template #footer>
        <div class="flex justify-end gap-2">
          <NButton @click="newFileModal = false">取消</NButton>
          <NButton type="primary" @click="createNewFile">创建</NButton>
        </div>
      </template>
    </NModal>

    <!-- 手动命名快照（FR-04-02） -->
    <NModal
      v-model:show="manualSnapshotModal"
      preset="card"
      title="保存命名快照"
      style="width: 440px"
    >
      <NInput
        v-model:value="manualSnapshotLabel"
        autofocus
        placeholder="如：调通列表渲染前"
        @keydown.enter="createManualSnapshot"
      />
      <div class="mt-1 text-xs text-gray-400">
        快照 = 一次 Git commit + 全量归档包；可在右侧「快照」面板对比与回滚
      </div>
      <template #footer>
        <div class="flex justify-end gap-2">
          <NButton @click="manualSnapshotModal = false">取消</NButton>
          <NButton type="primary" :loading="manualSnapshotSaving" @click="createManualSnapshot">
            保存快照
          </NButton>
        </div>
      </template>
    </NModal>

    <!-- 快照时间轴面板（Sprint 3） -->
    <SnapshotPanel
      v-model:show="snapshotPanelShow"
      :workspace-id="workspaceId"
      @rolled-back="onRolledBack"
    />

    <!-- 提交作业（Sprint 4） -->
    <SubmitDialog
      v-if="!isPracticeMode"
      v-model:show="submitDialogShow"
      :course-id="workspace?.courseId ?? 0"
    />

    <!-- 一键求助（Sprint 5） -->
    <HelpDialog
      v-model:show="helpDialogShow"
      :workspace-id="workspaceId"
    />
  </div>
</template>
