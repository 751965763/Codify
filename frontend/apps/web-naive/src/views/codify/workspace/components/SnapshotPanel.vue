<script setup lang="ts">
/**
 * 快照时间轴面板（Sprint 3，FR-04-02/04/05/06）：
 * 时间轴列表 + 手动命名快照 + 任意两快照 diff 对比 + 一键回滚 + 归档下载。
 */
import { computed, ref, watch } from 'vue';

import {
  NButton,
  NDrawer,
  NDrawerContent,
  NEmpty,
  NInput,
  NModal,
  NPagination,
  NPopconfirm,
  NSpin,
  NTag,
  useMessage,
} from 'naive-ui';

import {
  snapshotApi,
  type SnapshotApi,
} from '#/api/codify/snapshot';

import SnapshotDiffModal from './SnapshotDiffModal.vue';

const props = defineProps<{ show: boolean; workspaceId: number }>();
const emit = defineEmits<{
  (e: 'update:show', v: boolean): void;
  (e: 'rolled-back'): void;
}>();

const message = useMessage();
const loading = ref(false);
const snapshots = ref<SnapshotApi.SnapshotDTO[]>([]);
const giteaRepository = ref<SnapshotApi.GiteaRepositoryDTO | null>(null);
const total = ref(0);
const page = ref(1);
const fileSnapshot = ref<SnapshotApi.SnapshotDTO | null>(null);
const files = ref<SnapshotApi.SnapshotFile[]>([]);
const fileSearch = ref('');
const activeFile = ref('');
const fileContent = ref('');
const fileLoading = ref(false);
const filteredFiles = computed(() => {
  const query = fileSearch.value.trim().toLowerCase();
  return query ? files.value.filter((file) => file.path.toLowerCase().includes(query)) : files.value;
});

/** 对比选择：先点选 A，再点选 B 打开 diff */
const compareA = ref<SnapshotApi.SnapshotDTO | null>(null);
const diffModal = ref(false);
const diffA = ref<SnapshotApi.SnapshotDTO | null>(null);
const diffB = ref<SnapshotApi.SnapshotDTO | null>(null);

const TYPE_META: Record<string, { label: string; type: 'default' | 'info' | 'primary' | 'warning' }> = {
  AUTO: { label: '自动', type: 'default' },
  GUARD: { label: '回滚保护', type: 'warning' },
  MANUAL: { label: '手动', type: 'info' },
  SUBMIT: { label: '提交归档', type: 'primary' },
};

async function load() {
  if (!props.show || props.workspaceId <= 0) return;
  loading.value = true;
  try {
    const [result, repository] = await Promise.all([
      snapshotApi.page(props.workspaceId, page.value, 50),
      snapshotApi.giteaRepository(props.workspaceId),
    ]);
    snapshots.value = result.records ?? [];
    total.value = result.total ?? 0;
    giteaRepository.value = repository;
  } finally {
    loading.value = false;
  }
}

function shortTime(time: string) {
  return time?.replace('T', ' ').slice(0, 19) ?? '';
}

/** 对比选择逻辑：第一次点击选基准 A，第二次选目标 B（B 时间须晚于 A）。 */
function pickForCompare(item: SnapshotApi.SnapshotDTO) {
  if (!compareA.value) {
    compareA.value = item;
    message.info(`已选基准快照 #${item.id}，请再点击一个较新的快照完成对比`);
    return;
  }
  if (compareA.value.id === item.id) {
    compareA.value = null;
    return;
  }
  diffA.value = compareA.value;
  diffB.value = item;
  diffModal.value = true;
}

function onDiffClose() {
  diffModal.value = false;
  compareA.value = null;
}

async function rollback(item: SnapshotApi.SnapshotDTO) {
  try {
    const result = await snapshotApi.rollback(item.id);
    message.success(result.message || '已回滚');
    emit('rolled-back');
    await load();
  } catch {
    // 拦截器统一提示
  }
}

async function browseFiles(item: SnapshotApi.SnapshotDTO) {
  fileSnapshot.value = item;
  fileSearch.value = '';
  activeFile.value = '';
  fileContent.value = '';
  files.value = [];
  fileLoading.value = true;
  try {
    files.value = await snapshotApi.listFiles(item.id);
  } finally {
    fileLoading.value = false;
  }
}

async function readFile(path: string) {
  if (!fileSnapshot.value) return;
  activeFile.value = path;
  fileContent.value = '';
  fileLoading.value = true;
  try {
    fileContent.value = (await snapshotApi.readFileAt(fileSnapshot.value.id, path)).content;
  } catch (error) {
    message.error((error as Error).message || '文件读取失败');
  } finally {
    fileLoading.value = false;
  }
}

watch(
  () => [props.show, props.workspaceId],
  ([show]) => {
    if (show) void load();
  },
  { immediate: true },
);
</script>

<template>
  <NDrawer
    :show="show"
    :width="520"
    placement="right"
    @update:show="emit('update:show', $event)"
  >
    <NDrawerContent title="快照时间轴" closable>
      <div class="mb-3 flex items-center justify-between">
        <div class="text-xs text-gray-400">
          共 {{ total }} 份快照（自动快照保留最近 200 份，手动/提交归档全保留）
        </div>
        <NButton size="small" @click="load">刷新</NButton>
      </div>

      <a
        v-if="giteaRepository"
        :href="giteaRepository.webUrl"
        target="_blank"
        rel="noopener noreferrer"
        class="mb-3 flex items-center justify-between rounded-lg border border-[hsl(var(--codify-border))] px-3 py-2 text-xs text-[hsl(var(--codify-primary))]"
      >
        <span>在 Gitea 查看课程版本库与提交分支</span>
        <span aria-hidden="true">↗</span>
      </a>

      <div v-if="compareA" class="mb-2 rounded bg-blue-50 px-3 py-2 text-xs dark:bg-blue-900/30">
        对比基准已选：#{{ compareA.id }}（{{ compareA.gitCommit?.slice(0, 7) }}），
        点击另一个快照完成对比
        <NButton size="tiny" quaternary class="ml-1" @click="compareA = null">取消</NButton>
      </div>

      <div class="mb-3 flex items-center justify-end">
        <NPagination :page="page" :page-count="Math.max(1, Math.ceil(total / 50))" size="small" @update:page="page = $event; load()" />
      </div>

      <NSpin :show="loading">
        <NEmpty
          v-if="snapshots.length === 0 && !loading"
          description="暂无快照，编辑代码后会自动生成"
        />
        <div class="space-y-2">
          <div
            v-for="item in snapshots"
            :key="item.id"
            class="rounded-lg border border-gray-200 p-3 text-sm dark:border-gray-700"
          >
            <div class="mb-1 flex items-center justify-between gap-2">
              <div class="flex items-center gap-2">
                <NTag size="small" :bordered="false" :type="TYPE_META[item.type]?.type ?? 'default'">
                  {{ TYPE_META[item.type]?.label ?? item.type }}
                </NTag>
                <span class="font-medium">{{ item.label || `快照 #${item.id}` }}</span>
              </div>
              <span class="font-mono text-xs text-gray-400">
                {{ item.gitCommit?.slice(0, 7) }}
              </span>
            </div>
            <div class="mb-2 text-xs text-gray-500">
              {{ shortTime(item.createdAt) }} ·
              {{ item.type === 'AUTO' ? `变更 ${item.fileCount} 个文件` : `${item.fileCount} 个文件` }}
              <NTag
                v-if="item.archiveStatus === 'PENDING'"
                size="tiny"
                :bordered="false"
                type="warning"
                class="ml-1"
              >
                归档排队中
              </NTag>
              <NTag
                v-else-if="item.archiveStatus === 'FAILED'"
                size="tiny"
                :bordered="false"
                type="error"
                class="ml-1"
              >
                归档失败
              </NTag>
            </div>
            <div class="flex gap-2">
              <NButton size="tiny" @click="pickForCompare(item)">
                {{ compareA?.id === item.id ? '取消基准' : '对比' }}
              </NButton>
              <NButton size="tiny" @click="browseFiles(item)">查看文件</NButton>
              <NPopconfirm @positive-click="rollback(item)">
                <template #trigger>
                  <NButton size="tiny" type="warning" quaternary>回滚到此版本</NButton>
                </template>
                回滚会把当前工作区恢复为该快照内容（回滚前自动保存当前状态），确认？
              </NPopconfirm>
              <NButton
                v-if="item.storageKey"
                size="tiny"
                quaternary
                tag="a"
                :href="snapshotApi.archiveUrl(item.id)"
                target="_blank"
              >
                下载归档
              </NButton>
            </div>
          </div>
        </div>
      </NSpin>

      <template #footer>
        <div class="flex justify-end">
          <NButton @click="emit('update:show', false)">关闭</NButton>
        </div>
      </template>
    </NDrawerContent>

    <SnapshotDiffModal
      v-model:show="diffModal"
      :snapshot-a="diffA"
      :snapshot-b="diffB"
      @closed="onDiffClose"
    />
    <NModal :show="Boolean(fileSnapshot)" preset="card" title="历史版本文件" style="width: 960px" @update:show="fileSnapshot = null">
      <div class="mb-3"><NInput v-model:value="fileSearch" placeholder="按路径筛选文件" clearable /></div>
      <NSpin :show="fileLoading">
        <div class="flex h-[480px] gap-3">
          <div class="w-72 shrink-0 overflow-auto rounded border border-gray-200 p-2 dark:border-gray-700">
            <button
              v-for="file in filteredFiles"
              :key="file.path"
              type="button"
              class="mb-1 w-full rounded px-2 py-1 text-left font-mono text-xs hover:bg-gray-100 dark:hover:bg-gray-800"
              :class="{ 'bg-primary-50 dark:bg-primary-900': activeFile === file.path }"
              :title="file.path"
              @click="file.size <= 2 * 1024 * 1024 ? readFile(file.path) : message.warning('文件超过 2 MB，请通过 Gitea 查看')"
            >
              <div class="truncate">{{ file.path }}</div>
              <div class="text-gray-400">{{ file.size }} B</div>
            </button>
          </div>
          <pre class="min-w-0 flex-1 overflow-auto rounded border border-gray-200 p-3 font-mono text-xs dark:border-gray-700">{{ fileContent }}</pre>
        </div>
      </NSpin>
    </NModal>
  </NDrawer>
</template>
