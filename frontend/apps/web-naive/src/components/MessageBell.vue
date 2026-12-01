<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';
import { Bell, CircleCheckBig } from '@vben/icons';
import { NBadge, NButton, NEmpty, NPopover, NSpin } from 'naive-ui';

import { useMessageStore } from '#/store/message';

defineOptions({ name: 'MessageBell' });

const router = useRouter();
const store = useMessageStore();
const open = ref(false);
const loading = ref(false);
let timer: ReturnType<typeof setInterval> | undefined;

const title = computed(() =>
  store.unreadCount > 0 ? `${store.unreadCount} 条未读消息` : '消息中心',
);

async function refresh() {
  try {
    loading.value = true;
    await store.refreshLatest();
  } catch {
    // 保留上一次成功加载的数据，下一次轮询继续恢复。
  } finally {
    loading.value = false;
  }
}

async function toggle(value: boolean) {
  open.value = value;
  if (value) await refresh();
}

async function openMessage() {
  open.value = false;
  await router.push('/message-center');
}

async function markRead(id: number) {
  try {
    await store.markRead(id);
  } catch {
    // 已读操作失败时保持未读状态，由用户重试。
  }
}

onMounted(() => {
  void refresh();
  timer = setInterval(() => {
    if (document.visibilityState === 'visible') void store.refreshUnread();
  }, 60_000);
});

onBeforeUnmount(() => {
  if (timer) clearInterval(timer);
});
</script>

<template>
  <NPopover :show="open" trigger="manual" placement="bottom-end" @update:show="toggle">
    <template #trigger>
      <NBadge :count="store.unreadCount" :overflow-count="99" :show-zero="false">
        <NButton quaternary :aria-label="title" @click="toggle(!open)">
          <Bell class="size-5" />
        </NButton>
      </NBadge>
    </template>
    <div class="w-80 max-w-[calc(100vw-2rem)]">
      <div class="flex items-center justify-between border-b border-border px-4 py-3">
        <span class="font-medium">消息中心</span>
        <NButton size="tiny" quaternary :disabled="store.unreadCount === 0" @click="store.markAllRead">
          <template #icon><CircleCheckBig /></template>
          全部已读
        </NButton>
      </div>
      <div class="min-h-32">
        <NSpin :show="loading && store.latest.length === 0">
          <div v-if="!loading && store.latest.length === 0" class="py-8">
            <NEmpty description="暂无消息" />
          </div>
          <button
            v-for="item in store.latest"
            v-else
            :key="item.id"
            type="button"
            class="flex w-full gap-3 border-b border-border px-4 py-3 text-left hover:bg-accent"
            @click="markRead(item.id)"
          >
            <span v-if="!item.read" class="mt-1.5 size-2 shrink-0 rounded-full bg-primary" />
            <span v-else class="mt-1.5 size-2 shrink-0" />
            <span class="min-w-0">
              <span class="block truncate text-sm font-medium">{{ item.title }}</span>
              <span class="mt-1 block truncate text-xs text-muted-foreground">{{ item.content }}</span>
            </span>
          </button>
        </NSpin>
      </div>
      <NButton block quaternary class="mt-1" @click="openMessage">查看全部消息</NButton>
    </div>
  </NPopover>
</template>
