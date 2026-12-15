<script setup lang="ts">
import type * as Monaco from 'monaco-editor';
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue';

import {
  NAlert,
  NButton,
  NDrawer,
  NDrawerContent,
  NEmpty,
  NSpin,
  NTag,
  useMessage,
} from 'naive-ui';

import { assignmentApi, type AssignmentApi } from '#/api/codify/assignment';
import { languageForFileName, monaco, setupMonaco } from '#/codify/editor/monaco';

const props = withDefaults(
  defineProps<{
    assignmentId: number;
    initialBranch?: string;
    show: boolean;
    title?: string;
  }>(),
  { initialBranch: '', title: '作业' },
);
const emit = defineEmits<{ (e: 'update:show', value: boolean): void }>();

const message = useMessage();
const loading = ref(false);
const treeLoading = ref(false);
const fileLoading = ref(false);
const errorMessage = ref('');
const repository = ref<AssignmentApi.GiteaBranches | null>(null);
const commits = ref<AssignmentApi.GiteaCommit[]>([]);
const activeCommit = ref('');
const tree = ref<AssignmentApi.GiteaTree | null>(null);
const file = ref<AssignmentApi.GiteaFile | null>(null);
const activeBranch = ref('');
const activePath = ref('');
const editorHost = ref<HTMLDivElement | null>(null);

let editor: Monaco.editor.IStandaloneCodeEditor | null = null;
let model: Monaco.editor.ITextModel | null = null;

const currentBranch = computed(() =>
  repository.value?.branches.find((branch) => branch.name === activeBranch.value),
);

async function loadBranches() {
  loading.value = true;
  errorMessage.value = '';
  repository.value = null;
  commits.value = [];
  activeCommit.value = '';
  tree.value = null;
  file.value = null;
  activeBranch.value = '';
  clearModel();
  try {
    repository.value = await assignmentApi.listGiteaBranches(props.assignmentId);
    const initial = repository.value.branches.find(
      (branch) => branch.name === props.initialBranch,
    );
    activeBranch.value = initial?.name ?? repository.value.branches[0]?.name ?? '';
    if (activeBranch.value) await loadTree();
  } catch (error) {
    errorMessage.value = (error as Error).message || 'Gitea 分支加载失败';
  } finally {
    loading.value = false;
  }
}

async function selectBranch(branch: string) {
  if (branch === activeBranch.value) return;
  activeBranch.value = branch;
  activePath.value = '';
  activeCommit.value = '';
  commits.value = [];
  tree.value = null;
  file.value = null;
  await loadTree();
}

async function loadTree() {
  if (!activeBranch.value) return;
  const branch = activeBranch.value;
  treeLoading.value = true;
  errorMessage.value = '';
  clearModel();
  try {
    const history = await assignmentApi.giteaCommits(props.assignmentId, branch);
    commits.value = history.commits;
    tree.value = await assignmentApi.giteaTree(
      props.assignmentId, branch, activeCommit.value,
    );
    const first = tree.value.files[0];
    if (first) await openFile(first.path);
  } catch (error) {
    errorMessage.value = (error as Error).message || '分支文件加载失败';
  } finally {
    treeLoading.value = false;
  }
}

async function selectCommit(commitId: string) {
  activeCommit.value = commitId;
  activePath.value = '';
  file.value = null;
  await loadTree();
}

async function openFile(path: string) {
  activePath.value = path;
  file.value = null;
  clearModel();
  fileLoading.value = true;
  try {
    file.value = await assignmentApi.giteaFile(
      props.assignmentId,
      activeBranch.value,
      path,
      activeCommit.value,
    );
    if (!file.value.binary) {
      setupMonaco();
      await nextTick();
      if (!editor && editorHost.value) {
        editor = monaco.editor.create(editorHost.value, {
          automaticLayout: true,
          fontSize: 13,
          readOnly: true,
          theme: 'vs-dark',
        });
      }
      model?.dispose();
      model = monaco.editor.createModel(
        file.value.content ?? '',
        languageForFileName(path),
      );
      editor?.setModel(model);
    }
  } catch (error) {
    message.error((error as Error).message || '文件读取失败');
  } finally {
    fileLoading.value = false;
  }
}

function clearModel() {
  model?.dispose();
  model = null;
  editor?.setModel(null);
}

function formatSize(size: number) {
  return size < 1024 ? `${size} B` : `${(size / 1024).toFixed(1)} KB`;
}

/**
 * 分支主标题优先显示学生姓名。
 *
 * 后端已补 studentName（昵称优先）；旧镜像或查不到用户时回退到「学生 {id}」，
 * 保证列表不会出现空白。
 */
function branchLabel(branch: AssignmentApi.GiteaBranch) {
  const name = (branch.studentName ?? '').trim();
  return name ? `${name}（学号 ${branch.giteaUsername}）` : `学生 ${branch.studentId}`;
}

watch(
  () => props.show,
  async (show) => {
    if (show) {
      await nextTick();
      await loadBranches();
    } else {
      model?.dispose();
      model = null;
      editor?.setModel(null);
    }
  },
);

onBeforeUnmount(() => {
  model?.dispose();
  editor?.dispose();
});
</script>

<template>
  <NDrawer
    :show="show"
    :width="1040"
    placement="right"
    @update:show="emit('update:show', $event)"
  >
    <NDrawerContent :title="`Gitea 分支 · ${title}`" closable>
      <div class="mb-3 flex flex-wrap items-center justify-between gap-2 text-xs text-gray-500">
        <span>分支按学生姓名展示，标签为 Gitea 用户名；选择历史提交可查看该版本的全部文件。</span>
        <NButton
          v-if="currentBranch"
          size="tiny"
          tag="a"
          :href="currentBranch.webUrl"
          target="_blank"
          rel="noopener noreferrer"
        >
          在 Gitea 打开
        </NButton>
      </div>

      <NAlert v-if="errorMessage" type="error" class="mb-3" :title="errorMessage" />
      <NEmpty
        v-if="!loading && repository && !repository.enabled"
        description="Gitea 未启用或尚未配置"
        class="py-16"
      />
      <NEmpty
        v-else-if="!loading && repository?.branches.length === 0"
        description="当前作业尚无已同步的学生 Gitea 分支"
        class="py-16"
      />

      <div v-else-if="repository" class="flex h-[560px] gap-3">
        <div class="w-72 shrink-0 overflow-auto rounded border border-gray-200 p-2 dark:border-gray-700">
          <div class="mb-2 px-2 text-xs text-gray-400">学生分支</div>
          <button
            v-for="branch in repository.branches"
            :key="branch.name"
            type="button"
            class="mb-1 w-full rounded px-2 py-2 text-left hover:bg-gray-100 dark:hover:bg-gray-800"
            :class="{ 'bg-primary-50 text-primary-700': activeBranch === branch.name }"
            @click="selectBranch(branch.name)"
          >
            <div class="flex items-center gap-2 text-sm font-medium">
              <span class="truncate" :title="branchLabel(branch)">
                {{ branchLabel(branch) }}
              </span>
              <NTag size="tiny" :bordered="false">Gitea {{ branch.giteaUsername }}</NTag>
            </div>
            <div class="mt-1 truncate font-mono text-xs text-gray-400" :title="branch.name">
              {{ branch.name }}
            </div>
            <div class="mt-1 font-mono text-xs text-gray-400">
              {{ branch.commitId.slice(0, 8) }}
            </div>
          </button>
        </div>

        <div class="flex min-w-0 flex-1 gap-3">
          <div class="w-48 shrink-0 overflow-auto rounded border border-gray-200 p-2 dark:border-gray-700">
            <div class="mb-2 px-2 text-xs text-gray-400">提交历史</div>
            <button
              v-for="commit in commits"
              :key="commit.commitId"
              type="button"
              class="mb-1 w-full rounded px-2 py-1 text-left hover:bg-gray-100 dark:hover:bg-gray-800"
              :class="{ 'bg-primary-50 text-primary-700': activeCommit === commit.commitId }"
              :title="commit.message"
              @click="selectCommit(commit.commitId)"
            >
              <div class="font-mono text-xs">{{ commit.commitId.slice(0, 8) }}</div>
              <div class="truncate text-xs text-gray-400">{{ commit.message }}</div>
            </button>
          </div>
          <div class="w-48 shrink-0 overflow-auto rounded border border-gray-200 p-2 dark:border-gray-700">
            <div class="mb-2 truncate px-2 text-xs text-gray-400" :title="activeBranch">
              {{ activeBranch }}
            </div>
            <button
              v-for="entry in tree?.files ?? []"
              :key="entry.path"
              type="button"
              class="mb-1 w-full rounded px-2 py-1 text-left font-mono text-xs hover:bg-gray-100 dark:hover:bg-gray-800"
              :class="{ 'bg-primary-50 text-primary-700': activePath === entry.path }"
              :title="`${entry.path} · ${formatSize(entry.size)}`"
              @click="openFile(entry.path)"
            >
              <div class="truncate">{{ entry.path.split('/').pop() }}</div>
              <div class="truncate text-gray-400">{{ entry.path }}</div>
            </button>
          </div>

          <div class="min-w-0 flex-1 rounded border border-gray-200 dark:border-gray-700">
            <NSpin :show="treeLoading || fileLoading">
              <NEmpty
                v-if="file?.binary"
                description="该文件为二进制内容，请通过 Gitea 查看或下载"
                class="py-20"
              />
              <div v-show="!file?.binary" ref="editorHost" class="h-[552px]" />
            </NSpin>
          </div>
        </div>
      </div>
      <NSpin v-else :show="loading"><div class="h-24" /></NSpin>
    </NDrawerContent>
  </NDrawer>
</template>
