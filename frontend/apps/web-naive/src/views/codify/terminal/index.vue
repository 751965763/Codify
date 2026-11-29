<script setup lang="ts">
defineOptions({ name: 'TerminalIndex' });
import { onMounted } from 'vue';
import { useRoute } from 'vue-router';
import { openRouteInNewWindow } from '@vben/utils';

/**
 * Legacy route /terminal/:hostId compatibility redirect.
 * V4+ moved to multi-tab terminal management at /terminal-manage (opens in new window).
 */
const route = useRoute();

onMounted(() => {
  const hostId = route.params.hostId;
  const url =
    hostId != null && hostId !== ''
      ? `/terminal-manage?hostId=${hostId}`
      : '/terminal-manage';
  openRouteInNewWindow(url);
});
</script>

<template>
  <div class="flex h-full items-center justify-center text-gray-400">
    正在打开终端管理页（新窗口）...
  </div>
</template>
