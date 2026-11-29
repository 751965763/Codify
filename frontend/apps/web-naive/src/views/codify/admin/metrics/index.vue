<script setup lang="ts">
/**
 * 平台监控（Sprint 6，FR-09-01）：在线编辑人数、预览请求量与错误率、
 * 快照失败率、浏览器错误上报量、分享链接打开次数、待处理求助单。
 */
defineOptions({ name: 'AdminMetrics' });

import { onMounted, ref } from 'vue';

import { NButton, NCard, NSpin, NStatistic } from 'naive-ui';

import { requestClient } from '#/api/request';

const loading = ref(false);
const metrics = ref<Record<string, number> | null>(null);

async function load() {
  loading.value = true;
  try {
    metrics.value = await requestClient.get<Record<string, number>>('/v1/admin/metrics');
  } finally {
    loading.value = false;
  }
}

onMounted(load);
</script>

<template>
  <div class="p-4">
    <div class="mb-3 flex items-center justify-between">
      <div class="text-base font-semibold">平台监控</div>
      <NButton size="small" @click="load">刷新</NButton>
    </div>
    <NSpin :show="loading">
      <div v-if="metrics" class="grid grid-cols-2 gap-4 lg:grid-cols-4">
        <NCard size="small">
          <NStatistic label="在线编辑（5 分钟活跃工作区）" :value="metrics.onlineEditing ?? 0" />
        </NCard>
        <NCard size="small">
          <NStatistic label="预览请求量（本次启动累计）" :value="metrics.previewRequests ?? 0" />
        </NCard>
        <NCard size="small">
          <NStatistic label="预览错误率" :value="`${((metrics.previewErrorRate ?? 0) * 100).toFixed(2)}%`" />
        </NCard>
        <NCard size="small">
          <NStatistic label="快照失败率" :value="`${((metrics.snapshotFailRate ?? 0) * 100).toFixed(2)}%`" />
        </NCard>
        <NCard size="small">
          <NStatistic label="快照总数（归档 DONE/FAILED）" :value="metrics.snapshotTotal ?? 0" />
        </NCard>
        <NCard size="small">
          <NStatistic label="浏览器错误上报（24h）" :value="metrics.browserErrors24h ?? 0" />
        </NCard>
        <NCard size="small">
          <NStatistic label="分享链接打开次数（累计）" :value="metrics.shareViewCount ?? 0" />
        </NCard>
        <NCard size="small">
          <NStatistic label="待处理求助单" :value="metrics.helpPending ?? 0" />
        </NCard>
      </div>
    </NSpin>
    <div class="mt-4 text-xs text-gray-400">
      指标口径：在线编辑=最近 5 分钟活跃工作区数；预览请求为进程内计数（重启清零，
      生产接 Micrometer/Prometheus）；快照失败率=FAILED/(DONE+FAILED)；分享打开次数=链接累计访问。
    </div>
  </div>
</template>
