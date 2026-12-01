<script setup lang="ts">
/**
 * 快照差异对比（FR-04-04）：Monaco DiffEditor 并排展示两个快照版本。
 * 快照 A / B 由父组件（快照面板）选择，文件列表来自快照 diff 接口。
 */
import { nextTick, onBeforeUnmount, ref, watch } from 'vue';

import { NButton, NEmpty, NModal, NSpin, NTag } from 'naive-ui';

import { languageForFileName, monaco, setupMonaco, type Monaco } from '#/codify/editor/monaco';
import { snapshotApi, type SnapshotApi } from '#/api/codify/snapshot';

const props = defineProps<{
  /** 对比基准（旧版本） */
  snapshotA: null | SnapshotApi.SnapshotDTO;
  /** 对比目标（新版本） */
  snapshotB: null | SnapshotApi.SnapshotDTO;
  show: boolean;
}>();
const emit = defineEmits<{ (e: 'update:show', v: boolean): void }>();

const loading = ref(false);
const entries = ref<SnapshotApi.DiffEntry[]>([]);
const activePath = ref('');
const activeEntry = ref<SnapshotApi.DiffEntry | null>(null);

const originalHost = ref<HTMLDivElement | null>(null);
let diffEditor: Monaco.editor.IStandaloneDiffEditor | null = null;
let originalModel: Monaco.editor.ITextModel | null = null;
let modifiedModel: Monaco.editor.ITextModel | null = null;

const TYPE_COLOR: Record<string, 'error' | 'info' | 'warning'> = {
  ADD: 'success' as never,
  DELETE: 'error',
  MODIFY: 'warning',
};

function entryPath(entry: SnapshotApi.DiffEntry): string {
  return entry.newPath ?? entry.oldPath ?? '';
}

async function loadDiff() {
  if (!props.snapshotA || !props.snapshotB) return;
  loading.value = true;
  try {
    entries.value =
      (await snapshotApi.diff(props.snapshotA.id, props.snapshotB.id)) ?? [];
    const first = entries.value[0];
    if (first) {
      activePath.value = entryPath(first);
      activeEntry.value = first;
      await showFile();
    }
  } finally {
    loading.value = false;
  }
}

async function showFile() {
  if (!props.snapshotA || !props.snapshotB || !activePath.value) return;
  setupMonaco();
  await nextTick();
  if (!diffEditor && originalHost.value) {
    diffEditor = monaco.editor.createDiffEditor(originalHost.value, {
      automaticLayout: true,
      readOnly: true,
      renderSideBySide: true,
    });
  }
  if (!diffEditor) return;

  const lang = languageForFileName(activePath.value);
  let oldContent = '';
  let newContent = '';
  if (activeEntry.value?.changeType !== 'DELETE' && activeEntry.value?.changeType !== 'ADD') {
    try {
      oldContent = (await snapshotApi.readFileAt(props.snapshotA.id, activeEntry.value?.oldPath || activePath.value)).content;
    } catch {
      oldContent = '';
    }
  }
  if (activeEntry.value?.changeType !== 'ADD' && activeEntry.value?.changeType !== 'DELETE') {
    try {
      newContent = (await snapshotApi.readFileAt(props.snapshotB.id, activeEntry.value?.newPath || activePath.value)).content;
    } catch {
      newContent = '';
    }
  }
  originalModel?.dispose();
  modifiedModel?.dispose();
  originalModel = monaco.editor.createModel(oldContent, lang);
  modifiedModel = monaco.editor.createModel(newContent, lang);
  diffEditor.setModel({ modified: modifiedModel, original: originalModel });
}

function selectEntry(entry: SnapshotApi.DiffEntry) {
  activeEntry.value = entry;
  activePath.value = entryPath(entry);
  void showFile();
}

function close() {
  emit('update:show', false);
}

watch(
  () => props.show,
  async (v) => {
    if (v) {
      await nextTick();
      await loadDiff();
    }
  },
);

onBeforeUnmount(() => {
  originalModel?.dispose();
  modifiedModel?.dispose();
  diffEditor?.dispose();
  diffEditor = null;
});
</script>

<template>
  <NModal
    :show="show"
    preset="card"
    title="快照差异对比"
    style="width: 960px"
    @update:show="close"
  >
    <div class="mb-2 flex items-center gap-2 text-xs text-gray-500">
      <span>基准：</span>
      <NTag size="small">
        {{ snapshotA?.label || snapshotA?.type }} #{{
          snapshotA?.gitCommit?.slice(0, 7)
        }}
      </NTag>
      <span>→</span>
      <span>目标：</span>
      <NTag size="small" type="info">
        {{ snapshotB?.label || snapshotB?.type }} #{{
          snapshotB?.gitCommit?.slice(0, 7)
        }}
      </NTag>
    </div>

    <NSpin :show="loading">
      <div v-if="entries.length === 0 && !loading" class="py-8 text-center">
        <NEmpty description="两个快照之间无文件差异" />
      </div>
      <div v-else class="flex gap-3" style="height: 480px">
        <div class="w-56 shrink-0 overflow-auto border border-gray-200 rounded p-1 dark:border-gray-700">
          <div
            v-for="entry in entries"
            :key="entryPath(entry)"
            class="flex cursor-pointer items-center justify-between gap-1 rounded px-2 py-1 text-xs hover:bg-gray-100 dark:hover:bg-gray-700"
            :class="{ 'bg-primary-50 text-primary-700': activePath === entryPath(entry) }"
            @click="selectEntry(entry)"
          >
            <span class="truncate" :title="entryPath(entry)">
              <template v-if="entry.oldPath && entry.newPath && entry.oldPath !== entry.newPath">
                {{ entry.oldPath }} → {{ entry.newPath }}
              </template>
              <template v-else>{{ entryPath(entry).split('/').pop() }}</template>
            </span>
            <NTag size="tiny" :bordered="false" :type="(TYPE_COLOR[entry.changeType] ?? 'default') as never">
              {{ entry.changeType }}
            </NTag>
          </div>
        </div>
        <div class="min-w-0 flex-1 border border-gray-200 dark:border-gray-700">
          <div ref="originalHost" class="h-full" />
        </div>
      </div>
    </NSpin>

    <template #footer>
      <div class="flex justify-end">
        <NButton @click="close">关闭</NButton>
      </div>
    </template>
  </NModal>
</template>
