<script lang="ts" setup>
defineOptions({ name: 'DashboardAnalytics' });
import type { AnalysisOverviewItem } from '@vben/common-ui';

import { onMounted, ref } from 'vue';

import { AnalysisChartCard, AnalysisOverview } from '@vben/common-ui';

import {
  NEmpty,
  NProgress,
  NSpin,
  NTag,
} from 'naive-ui';

import { getChapterProgress } from '#/api/system/chapter';
import { rankList } from '#/api/system/rank';
import { listOnlineByChapter, type ExamChapterVO } from '#/api/shellforge/exam-question';
import type { ProgressResponse } from '#/api/system/chapter';
import type { RankVO } from '#/api/system/rank';

// ===================== 学习卡片进度 =====================
const loading = ref(false);
const progress = ref<ProgressResponse | null>(null);

// ===================== 上机练习进度 =====================
const examChapters = ref<ExamChapterVO[]>([]);
const examTotalQuestions = ref(0);
const examCompletedQuestions = ref(0);

// ===================== 排行榜 =====================
const rankData = ref<RankVO[]>([]);

// ===================== 概览数据 =====================
const overviewItems = ref<AnalysisOverviewItem[]>([
  {
    color: '#3b82f6',
    icon: 'lucide:book-open',
    title: '学习卡片',
    totalTitle: '总卡片数',
    totalValue: 0,
    value: 0,
  },
  {
    color: '#22c55e',
    icon: 'lucide:check-circle',
    title: '卡片已学',
    totalTitle: '完成数',
    totalValue: 0,
    value: 0,
  },
  {
    color: '#f59e0b',
    icon: 'lucide:clipboard-list',
    title: '上机题目',
    totalTitle: '已上线题目',
    totalValue: 0,
    value: 0,
  },
  {
    color: '#ef4444',
    icon: 'lucide:trophy',
    title: '练习完成',
    totalTitle: '已完成题目',
    totalValue: 0,
    value: 0,
  },
]);

async function loadAnalytics() {
  loading.value = true;
  try {
    const [progressRes, examRes, rankRes] = await Promise.all([
      getChapterProgress(),
      listOnlineByChapter(),
      rankList(),
    ]);

    progress.value = progressRes;
    examChapters.value = examRes ?? [];
    rankData.value = (rankRes ?? []).slice(0, 10);

    // 计算上机题目汇总
    examTotalQuestions.value = examChapters.value.reduce(
      (sum, ch) => sum + (ch.totalQuestions || 0),
      0,
    );
    examCompletedQuestions.value = examChapters.value.reduce(
      (sum, ch) => sum + (ch.completedQuestions || 0),
      0,
    );

    // 更新概览数据
    overviewItems.value = [
      {
        color: '#3b82f6',
        icon: 'lucide:book-open',
        title: '学习卡片',
        totalTitle: '总卡片数',
        totalValue: progressRes?.global?.totalCards ?? 0,
        value: progressRes?.global?.doneCards ?? 0,
      },
      {
        color: '#22c55e',
        icon: 'lucide:check-circle',
        title: '学习进度',
        totalTitle: '完成率',
        totalValue: progressRes?.global?.percent ?? 0,
        value: progressRes?.global?.unlockedChapters ?? 0,
      },
      {
        color: '#f59e0b',
        icon: 'lucide:clipboard-list',
        title: '上机题目',
        totalTitle: '已上线题目',
        totalValue: examTotalQuestions.value,
        value: examCompletedQuestions.value,
      },
      {
        color: '#ef4444',
        icon: 'lucide:trophy',
        title: '练习完成',
        totalTitle: '已完成题目',
        totalValue: examTotalQuestions.value,
        value: examCompletedQuestions.value,
      },
    ];
  } catch {
    // 拦截器统一处理
  } finally {
    loading.value = false;
  }
}

onMounted(() => {
  loadAnalytics();
});
</script>

<template>
  <div class="p-5">
    <NSpin :show="loading">
      <!-- 概览卡片 -->
      <AnalysisOverview :items="overviewItems" />

      <!-- 学习卡片章节进度 -->
      <AnalysisChartCard class="mt-5" title="学习卡片 - 章节进度">
        <div v-if="progress?.chapters?.length" class="space-y-4 p-2">
          <div
            v-for="ch in progress.chapters"
            :key="ch.chapterId"
            class="flex items-center gap-4"
          >
            <div class="w-32 flex-shrink-0 truncate text-sm">
              {{ ch.chapterName }}
            </div>
            <NProgress
              type="line"
              :percentage="ch.percent"
              :show-indicator="true"
              :height="16"
              class="flex-1"
            />
            <div class="w-20 flex-shrink-0 text-right text-xs text-gray-500">
              {{ ch.doneCards }}/{{ ch.totalCards }}
            </div>
            <NTag
              :type="ch.isUnlocked ? 'success' : 'default'"
              size="small"
              class="flex-shrink-0"
            >
              {{ ch.isUnlocked ? '已解锁' : '未解锁' }}
            </NTag>
          </div>
        </div>
        <NEmpty v-else description="暂无学习卡片进度数据" class="py-8" />
      </AnalysisChartCard>

      <!-- 上机练习章节进度 -->
      <AnalysisChartCard class="mt-5" title="上机练习 - 章节进度">
        <div v-if="examChapters.length" class="space-y-4 p-2">
          <div
            v-for="ch in examChapters"
            :key="ch.chapterId ?? 'none'"
            class="flex items-center gap-4"
          >
            <div class="w-32 flex-shrink-0 truncate text-sm">
              {{ ch.chapterName }}
            </div>
            <NProgress
              type="line"
              :percentage="ch.totalQuestions > 0 ? Math.round((ch.completedQuestions / ch.totalQuestions) * 100) : 0"
              :show-indicator="true"
              :height="16"
              class="flex-1"
            />
            <div class="w-20 flex-shrink-0 text-right text-xs text-gray-500">
              {{ ch.completedQuestions }}/{{ ch.totalQuestions }}
            </div>
            <NTag
              :type="ch.unlocked ? 'success' : 'default'"
              size="small"
              class="flex-shrink-0"
            >
              {{ ch.unlocked ? '已解锁' : '未解锁' }}
            </NTag>
          </div>
        </div>
        <NEmpty v-else description="暂无上机练习数据" class="py-8" />
      </AnalysisChartCard>

      <!-- 排行榜 -->
      <AnalysisChartCard class="mt-5" title="练习排行榜 (Top 10)">
        <div v-if="rankData.length" class="p-2">
          <div
            v-for="(item, index) in rankData"
            :key="item.userId"
            class="flex items-center gap-4 border-b border-gray-100 py-2 last:border-0 dark:border-gray-800"
          >
            <div
              class="flex h-8 w-8 flex-shrink-0 items-center justify-center rounded-full text-sm font-bold"
              :class="{
                'bg-yellow-400 text-white': index === 0,
                'bg-gray-300 text-white': index === 1,
                'bg-orange-400 text-white': index === 2,
                'bg-gray-200 text-gray-600 dark:bg-gray-700 dark:text-gray-300': index > 2,
              }"
            >
              {{ index + 1 }}
            </div>
            <div class="flex-1 truncate text-sm">
              {{ item.username || `用户${item.userId}` }}
            </div>
            <div class="flex-shrink-0 text-xs text-gray-500">
              练习 {{ item.sessionCount ?? 0 }} 次
            </div>
            <div class="flex-shrink-0 text-sm font-semibold text-blue-500">
              {{ item.totalScore ?? 0 }} 分
            </div>
          </div>
        </div>
        <NEmpty v-else description="暂无排行数据" class="py-8" />
      </AnalysisChartCard>
    </NSpin>
  </div>
</template>
