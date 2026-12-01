<script setup lang="ts">
/**
 * 课程版本库面板（课程详情抽屉「版本库」页签）。
 *
 * 课程与 Gitea 仓库为推导式 1:1 映射（org=codify-c{courseId}，repo=course-{courseId}），
 * 无需手工建仓。仓库为私有：浏览器直接打开 webUrl 需先登录 Gitea，
 * 学生日常浏览走作业管理的分支浏览器（后端带 token 调 API）。
 */
defineOptions({ name: 'CourseRepoPanel' });

import { onMounted, ref } from 'vue';

import {
  NAlert,
  NButton,
  NPopconfirm,
  NTable,
  NTag,
  useMessage,
} from 'naive-ui';

import { courseApi, type CourseApi } from '#/api/codify/course';

const props = defineProps<{
  courseId: number;
}>();

const message = useMessage();

const loading = ref(false);
const syncing = ref(false);
const repo = ref<CourseApi.GiteaRepositoryDTO | null>(null);
const branches = ref<CourseApi.GiteaBranchDTO[]>([]);
const branchError = ref('');

async function load() {
  loading.value = true;
  branchError.value = '';
  try {
    repo.value = await courseApi.giteaRepository(props.courseId);
    if (repo.value?.enabled) {
      try {
        branches.value = (await courseApi.giteaBranches(props.courseId)) ?? [];
      } catch {
        // 仓库尚未创建或 Gitea 暂不可达：展示空列表，不阻塞信息卡
        branches.value = [];
        branchError.value = '分支列表读取失败（仓库可能尚未创建，可点击「立即同步」初始化）';
      }
    }
  } finally {
    loading.value = false;
  }
}

async function sync() {
  syncing.value = true;
  try {
    const result = await courseApi.giteaSync(props.courseId);
    if (result.failed > 0) {
      message.warning(
        `同步完成：成功 ${result.synced} 个，失败 ${result.failed} 个${result.errors.length > 0 ? ` · ${result.errors[0]}` : ''}`,
      );
    } else {
      message.success(`同步成功：已推送 ${result.synced} 个学生工作区`);
    }
    await load();
  } catch {
    // 错误提示由 request 拦截器统一处理
  } finally {
    syncing.value = false;
  }
}

function copyUrl(url: string) {
  navigator.clipboard?.writeText(url).then(
    () => message.success('仓库地址已复制'),
    () => message.warning('复制失败，请手动选择复制'),
  );
}

onMounted(load);
</script>

<template>
  <div>
    <!-- Gitea 未启用 -->
    <NAlert v-if="repo && !repo.enabled" type="info" :show-icon="true">
      Gitea 集成未启用（环境变量 CODIFY_GITEA_ENABLED=false）。启用后每门课程自动拥有一个私有版本库。
    </NAlert>

    <template v-else-if="repo">
      <!-- 仓库信息卡 -->
      <div
        class="mb-4 rounded-lg border border-gray-200 bg-gray-50/60 p-3 dark:border-gray-700 dark:bg-gray-800/60"
      >
        <div class="mb-2 flex flex-wrap items-center gap-2">
          <div class="text-sm font-medium">课程版本库</div>
          <NTag size="small" :bordered="false" type="info">私有</NTag>
          <NTag size="small" :bordered="false">
            {{ branches.length }} 个学生分支
          </NTag>
          <NButton
            size="tiny"
            quaternary
            type="primary"
            class="ml-auto"
            @click="load"
          >
            刷新
          </NButton>
        </div>
        <div class="mb-1 flex items-center gap-2 text-xs">
          <span class="shrink-0 text-gray-500">组织 / 仓库：</span>
          <code class="truncate">{{ repo.organization }} / {{ repo.repository }}</code>
        </div>
        <div class="flex items-center gap-2 text-xs">
          <span class="shrink-0 text-gray-500">仓库地址：</span>
          <a
            class="truncate text-primary underline decoration-dotted"
            :href="repo.webUrl"
            rel="noopener noreferrer"
            target="_blank"
          >
            {{ repo.webUrl }}
          </a>
          <NButton size="tiny" quaternary @click="copyUrl(repo.webUrl)">
            复制
          </NButton>
        </div>
        <div class="mt-2 text-xs leading-relaxed text-gray-400">
          私有仓库：浏览器打开需先在 Gitea 登录。每个学生的快照推送到独立分支
          workspace-u{学生ID}，作业提交推送到 a{作业ID}-u{学生ID}。
        </div>
      </div>

      <!-- 同步操作 -->
      <div class="mb-4 flex items-center gap-2">
        <NPopconfirm @positive-click="sync">
          <template #trigger>
            <NButton size="small" type="primary" :loading="syncing">
              立即同步全部学生工作区
            </NButton>
          </template>
          将把每个学生工作区当前状态推送到 Gitea 对应分支（幂等，可重复执行），继续？
        </NPopconfirm>
        <span class="text-xs text-gray-400">
          新学期首次使用或学生代码未出现在 Gitea 时执行一次即可
        </span>
      </div>

      <!-- 分支列表 -->
      <div>
        <div class="mb-2 text-sm font-medium">学生分支</div>
        <div v-if="branchError" class="mb-2 text-xs text-amber-500">
          {{ branchError }}
        </div>
        <NTable size="small" :single-line="false">
          <thead>
            <tr>
              <th>分支</th>
              <th>最近提交</th>
              <th>提交时间</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="b in branches" :key="b.name">
              <td>
                <code class="text-xs">{{ b.name }}</code>
              </td>
              <td class="max-w-[220px] truncate text-xs" :title="b.message">
                {{ b.message || b.commitId.slice(0, 8) }}
              </td>
              <td class="text-xs whitespace-nowrap">{{ b.committedAt }}</td>
              <td>
                <a
                  class="text-xs text-primary underline decoration-dotted"
                  :href="b.webUrl"
                  rel="noopener noreferrer"
                  target="_blank"
                >
                  打开
                </a>
              </td>
            </tr>
            <tr v-if="branches.length === 0 && !branchError">
              <td class="py-4 text-center text-gray-400" colspan="4">
                暂无分支，点击「立即同步」把学生工作区推送到 Gitea
              </td>
            </tr>
          </tbody>
        </NTable>
      </div>
    </template>
  </div>
</template>
