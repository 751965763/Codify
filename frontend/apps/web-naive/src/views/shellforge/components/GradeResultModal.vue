<script setup lang="ts">
defineOptions({ name: 'GradeResultModal' });
import { computed, h } from 'vue';
import type { DataTableColumns } from 'naive-ui';
import { NIcon, NTag } from 'naive-ui';
import type {
  AiGradeResultDTO,
  GradeResultDTO,
  MatchDetailDTO,
} from '#/api/shellforge/exam-grade';
import {
  CheckCircleFilledIcon,
  CloseCircleFilledIcon,
  LoadingOutlinedIcon,
  RobotIcon,
} from '../icons';

const props = defineProps<{
  visible: boolean;
  result: GradeResultDTO | null;
  /** V7 新增：AI 评分结果 */
  aiResult?: AiGradeResultDTO | null;
  /** V7 新增：AI 评分中 */
  aiGrading?: boolean;
}>();

const emit = defineEmits<{
  (e: 'close'): void;
  /** V7 新增：触发 AI 评分 */
  (e: 'ai-grade'): void;
}>();

const ratePercent = computed(() => {
  if (!props.result) return 0;
  return Math.round(props.result.rate * 100);
});

const scoreColor = computed(() => {
  if (!props.result) return '#1890ff';
  const r = props.result.rate;
  if (r >= 0.8) return '#52c41a';
  if (r >= 0.5) return '#faad14';
  return '#ff4d4f';
});

/** AI 得分颜色 */
const aiScoreColor = computed(() => {
  if (!props.aiResult) return '#1890ff';
  const s = props.aiResult.score;
  const max = props.aiResult.maxScore || 100;
  const rate = max > 0 ? s / max : 0;
  if (rate >= 0.8) return '#52c41a';
  if (rate >= 0.5) return '#faad14';
  return '#ff4d4f';
});

/** AI 评分是否失败（score=0 且 comment 含"失败"） */
const aiFailed = computed(() => {
  if (!props.aiResult) return false;
  return props.aiResult.score === 0
    && !!props.aiResult.comment
    && props.aiResult.comment.includes('AI 评分失败');
});

interface DetailRow extends MatchDetailDTO {
  index: number;
  key: number;
}

const columns: DataTableColumns<DetailRow> = [
  { title: '序号', key: 'index', width: 60, align: 'center' },
  {
    title: '期望命令',
    key: 'expected',
    render: (row) => h('code', { class: 'text-xs' }, row.expected),
  },
  {
    title: '实际命令',
    key: 'actual',
    render: (row) =>
      row.actual
        ? h(
            'code',
            {
              class: [
                'text-xs',
                row.match ? 'text-green-600' : 'text-red-600',
              ],
            },
            row.actual,
          )
        : h('span', { class: 'text-xs text-gray-400 italic' }, '（无输入）'),
  },
  {
    title: '结果',
    key: 'result',
    width: 70,
    align: 'center',
    render: (row) =>
      h(
        NIcon,
        { size: 18, color: row.match ? '#22c55e' : '#ef4444' },
        () =>
          row.match
            ? h(CheckCircleFilledIcon)
            : h(CloseCircleFilledIcon),
      ),
  },
];

function detailRows(result: GradeResultDTO): DetailRow[] {
  return (result.details ?? []).map((d, i) => ({
    ...d,
    index: i + 1,
    key: i,
  }));
}
</script>

<template>
  <n-modal
    :show="visible"
    title="评分结果"
    preset="card"
    :style="{ width: '720px' }"
    :closable="true"
    :mask-closable="true"
    @update:show="(v: boolean) => { if (!v) emit('close') }"
  >
    <template v-if="result">
      <!-- 上半部分：原有评分概览 -->
      <div class="mb-4 flex items-center justify-center gap-6">
        <div class="text-center">
          <div
            class="text-5xl font-bold"
            :style="{ color: scoreColor }"
          >
            {{ result.score }}
          </div>
          <div class="mt-1 text-sm text-gray-500">
            得分 / {{ result.totalScore }} 分
          </div>
        </div>
        <div class="text-center">
          <n-progress
            type="circle"
            :percentage="ratePercent"
            :color="scoreColor"
            :stroke-width="7"
          />
          <div class="mt-1 text-sm text-gray-500">匹配率</div>
        </div>
        <div class="text-center">
          <div class="text-2xl font-semibold">
            {{ result.matched }} / {{ result.total }}
          </div>
          <div class="mt-1 text-sm text-gray-500">匹配命令数</div>
        </div>
      </div>

      <!-- 明细表格 -->
      <n-data-table
        :columns="columns"
        :data="detailRows(result)"
        :pagination="false"
        size="small"
        :max-height="180"
      />

      <!-- V7 新增：分隔线 + AI 评分区域 -->
      <n-divider class="!my-5">AI 智能评分</n-divider>

      <!-- AI 未评分时：按钮 -->
      <template v-if="!aiResult">
        <div class="mb-2 text-center">
          <n-button
            v-access="'ai:grade'"
            :loading="aiGrading"
            @click="emit('ai-grade')"
          >
            <template #icon><n-icon><RobotIcon /></n-icon></template>
            {{ aiGrading ? 'AI 评分中...' : 'AI 评一评' }}
          </n-button>
        </div>
        <div v-if="aiGrading" class="text-center text-sm text-gray-400">
          <n-icon><LoadingOutlinedIcon /></n-icon>正在调用 AI 模型进行智能评分，请稍候...
        </div>
      </template>

      <!-- AI 已评分 -->
      <template v-else>
        <!-- 失败提示 -->
        <n-alert
          v-if="aiFailed"
          type="warning"
          :title="aiResult.comment"
          show-icon
          class="mb-3"
        />

        <!-- 正常结果 -->
        <template v-if="!aiFailed">
          <div class="flex items-center justify-center gap-6 mb-4">
            <div class="text-center">
              <div
                class="text-4xl font-bold"
                :style="{ color: aiScoreColor }"
              >
                {{ aiResult.score }}
              </div>
              <div class="mt-1 text-xs text-gray-500">
                AI 得分 / {{ aiResult.maxScore }} 分
              </div>
            </div>
            <div class="text-center flex-1 max-w-[300px]">
              <p class="text-sm text-gray-700 text-left leading-relaxed">
                {{ aiResult.comment }}
              </p>
            </div>
          </div>

          <!-- 扣分项列表 -->
          <template v-if="aiResult.deductions && aiResult.deductions.length > 0">
            <h4 class="mb-2 text-xs font-medium text-gray-500">扣分项</h4>
            <n-list size="small" class="mb-3">
              <n-list-item
                v-for="(item, i) in aiResult.deductions"
                :key="i"
              >
                <div class="flex w-full items-center justify-between">
                  <span class="text-sm">{{ item.reason }}</span>
                  <n-tag type="error" size="small">{{ item.points }} 分</n-tag>
                </div>
              </n-list-item>
            </n-list>
          </template>
        </template>

        <!-- 重新 AI 评分按钮 -->
        <div class="text-center">
          <n-button
            v-access="'ai:grade'"
            size="small"
            :loading="aiGrading"
            @click="emit('ai-grade')"
          >
            <template #icon><n-icon><RobotIcon /></n-icon></template>
            重新 AI 评分
          </n-button>
        </div>
      </template>

      <div class="mt-5 text-center">
        <n-button type="primary" @click="emit('close')">关闭</n-button>
      </div>
    </template>

    <n-empty v-else description="暂无评分结果" />
  </n-modal>
</template>
