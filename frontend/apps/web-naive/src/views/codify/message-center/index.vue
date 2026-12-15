<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { CircleCheckBig, RotateCw } from '@vben/icons';
import {
  NButton,
  NEmpty,
  NPagination,
  NSpin,
  NTag,
} from 'naive-ui';

import { MessageApi, type MessageDTO } from '#/api/codify/message';
import { useMessageStore } from '#/store/message';

import PageHeader from '../components/PageHeader.vue';

defineOptions({ name: 'MessageCenter' });

const store = useMessageStore();
const loading = ref(false);
const records = ref<MessageDTO[]>([]);
const unreadOnly = ref(false);
const pagination = ref({ current: 1, size: 10, total: 0 });
const filterText = computed(() => (unreadOnly.value ? '仅看未读' : '全部消息'));

async function load() {
  try {
    loading.value = true;
    const page = await MessageApi.list({
      current: pagination.value.current,
      size: pagination.value.size,
      unreadOnly: unreadOnly.value,
    });
    records.value = page.records;
    pagination.value.total = page.total;
    await store.refreshUnread();
  } finally {
    loading.value = false;
  }
}

function changePage(page: number) {
  pagination.value.current = page;
  void load();
}

function changeFilter(value: boolean) {
  unreadOnly.value = value;
  pagination.value.current = 1;
  void load();
}

async function markRead(item: MessageDTO) {
  if (item.read) return;
  try {
    await store.markRead(item.id);
    item.read = true;
    if (unreadOnly.value) await load();
  } catch {
    // 未读状态不变，用户可以再次点击。
  }
}

async function markAllRead() {
  await store.markAllRead();
  if (unreadOnly.value) pagination.value.current = 1;
  await load();
}

onMounted(load);
</script>

<template>
  <div class="p-4 md:p-6">
    <PageHeader title="消息中心" description="作业提交、成绩与求助处理通知">
      <template #extra>
        <NButton :disabled="store.unreadCount === 0" @click="markAllRead">
          <template #icon><CircleCheckBig /></template>
          全部已读
        </NButton>
      </template>
    </PageHeader>

    <div class="mt-4 flex items-center justify-between rounded-lg border border-border bg-card px-4 py-3">
      <div class="flex items-center gap-3">
        <NTag :type="unreadOnly ? 'warning' : 'default'">{{ filterText }}</NTag>
        <span class="text-sm text-muted-foreground">共 {{ pagination.total }} 条</span>
      </div>
      <div class="flex gap-2">
        <NButton size="small" :type="unreadOnly ? 'default' : 'primary'" @click="changeFilter(false)">全部</NButton>
        <NButton size="small" :type="unreadOnly ? 'primary' : 'default'" @click="changeFilter(true)">未读</NButton>
        <NButton size="small" quaternary aria-label="刷新消息" @click="load">
          <template #icon><RotateCw /></template>
        </NButton>
      </div>
    </div>

    <NSpin :show="loading">
      <div v-if="records.length === 0 && !loading" class="rounded-lg border border-border bg-card py-16">
        <NEmpty :description="unreadOnly ? '没有未读消息' : '暂无消息'" />
      </div>
      <div v-else class="mt-4 space-y-3">
        <article
          v-for="item in records"
          :key="item.id"
          class="rounded-lg border border-border bg-card p-4 transition-colors"
          :class="item.read ? '' : 'border-primary/40'"
        >
          <div class="flex items-start justify-between gap-4">
            <div class="min-w-0">
              <div class="flex flex-wrap items-center gap-2">
                <h2 class="font-medium">{{ item.title }}</h2>
                <NTag v-if="!item.read" size="small" type="warning">未读</NTag>
              </div>
              <p class="mt-2 text-sm text-muted-foreground">{{ item.content }}</p>
            </div>
            <time class="shrink-0 text-xs text-muted-foreground">{{ new Date(item.createdAt).toLocaleString() }}</time>
          </div>
          <div v-if="!item.read" class="mt-3 text-right">
            <NButton size="small" tertiary @click="markRead(item)">标为已读</NButton>
          </div>
        </article>
      </div>
    </NSpin>

    <div v-if="pagination.total > pagination.size" class="mt-4 flex justify-end">
      <NPagination :page="pagination.current" :page-size="pagination.size" :item-count="pagination.total" @update:page="changePage" />
    </div>
  </div>
</template>
