<script setup lang="ts">
defineOptions({ name: 'LearningDrawer' });
import { computed, nextTick, onUnmounted, ref, watch } from 'vue';
import { marked } from 'marked';
import { useMessage } from 'naive-ui';
const message = useMessage();
import { completeLearning, heartbeatLearning, startLearning } from '#/api/system/learning';
import type { LearningRecordDTO } from '#/api/system/learning';
import type { LearningCardDTO } from '#/api/system/card';

const props = defineProps<{
  /** 控制弹窗显示（v-model:show） */
  show: boolean;
  /** 当前学习的卡片 */
  card: LearningCardDTO | null;
}>();

const emit = defineEmits<{
  'update:show': [value: boolean];
  /** 学习结束（完成或关闭），用于父组件刷新进度与列表 */
  finished: [];
}>();

const record = ref<LearningRecordDTO | null>(null);
const starting = ref(false);
const completing = ref(false);
let timer: ReturnType<typeof setInterval> | null = null;

const visible = computed({
  get: () => props.show,
  set: (v) => emit('update:show', v),
});

const isDone = computed(() => record.value?.status === 'DONE');

/** 已学完（DONE）则仅查看，禁用计时与完成按钮。 */
const viewOnly = computed(() => isDone.value);

const accumulated = computed(() => record.value?.accumulatedDurationSec ?? 0);
const required = computed(
  () => record.value?.requiredDurationSec ?? props.card?.requiredDurationSec ?? 180,
);
const requiredMinutes = computed(() => Math.max(1, Math.round(required.value / 60)));
const percent = computed(() => {
  if (required.value <= 0) return 0;
  return Math.min(100, Math.round((accumulated.value / required.value) * 100));
});
const remaining = computed(() => Math.max(0, required.value - accumulated.value));

const contentRef = ref<HTMLElement | null>(null);
/** 内容超出容器、需要滚动才能读完 */
const scrollRequired = ref(false);
/** 是否已滚动到内容底部 */
const readToBottom = ref(false);

/** 学习期间窗口是否失去过焦点（失焦即暂停计时，回到窗口自动恢复）。 */
const lostFocus = ref(false);

/** 判定"内容需要滚动"的容差（px）：容忍子像素/行高舍入带来的 1~2px 假溢出。 */
const OVERFLOW_EPS = 8;

/** 判定"已滚动到底"的容差（px）：取小值，避免最后一行尚未看到就被判为读完。 */
const BOTTOM_EPS = 4;

/** 阅读条件是否满足：内容无需滚动，或已滚动到底。 */
const canComplete = computed(() => !scrollRequired.value || readToBottom.value);

/** 卡片内容按 Markdown 渲染（支持图片等富文本），用于学习时查看。 */
const renderedContent = computed(
  () => (props.card?.content ? (marked.parse(props.card.content) as string) : ''),
);

/** 重新计算"是否需要滚动"与"是否已到底"。 */
function evaluateScroll() {
  const el = contentRef.value;
  if (!el) {
    scrollRequired.value = false;
    readToBottom.value = true;
    return;
  }
  const overflow = el.scrollHeight - el.clientHeight;
  scrollRequired.value = overflow > OVERFLOW_EPS;
  readToBottom.value =
    !scrollRequired.value ||
    el.scrollTop + el.clientHeight >= el.scrollHeight - BOTTOM_EPS;
}

/** 内容渲染后重新评估，并为尚未加载完成的图片挂一次性 load 监听（图片撑高会改变能否滚动）。 */
async function refreshScrollState() {
  await nextTick();
  evaluateScroll();
  const el = contentRef.value;
  if (!el) return;
  el.querySelectorAll('img').forEach((img) => {
    if (!img.complete) {
      img.addEventListener('load', evaluateScroll, { once: true });
    }
  });
}

function stopTimer() {
  if (timer) {
    clearInterval(timer);
    timer = null;
  }
}

function startTimer() {
  stopTimer();
  // 仅在学习中（未达标）、页面可见且未失焦时计时
  if (viewOnly.value || document.visibilityState !== 'visible' || lostFocus.value) {
    return;
  }
  timer = setInterval(async () => {
    if (!record.value || isDone.value) {
      stopTimer();
      return;
    }
    try {
      const res = await heartbeatLearning({
        recordId: record.value.id,
        deltaSec: 5,
        scrollRequired: scrollRequired.value,
        readToBottom: readToBottom.value,
      });
      record.value = res;
      if (isDone.value) {
        stopTimer();
      }
    } catch {
      // 心跳失败（如网络抖动）暂停计时，下次可见时重试
      stopTimer();
    }
  }, 5000);
}

function onVisibilityChange() {
  if (document.visibilityState === 'visible') {
    startTimer();
  } else {
    stopTimer();
  }
}

/** 学习期间窗口失焦：立即暂停计时（防切屏挂机）。 */
function onWindowBlur() {
  if (!props.show || viewOnly.value) {
    return;
  }
  lostFocus.value = true;
  stopTimer();
}

/** 回到窗口：清除失焦标记并恢复计时。 */
function onWindowFocus() {
  if (!props.show || viewOnly.value) {
    return;
  }
  if (lostFocus.value) {
    lostFocus.value = false;
    message.warning('已回到学习窗口，继续计时');
    startTimer();
  }
}

async function openStudy() {
  if (!props.card) {
    return;
  }
  record.value = null;
  scrollRequired.value = false;
  readToBottom.value = false;
  lostFocus.value = false;
  starting.value = true;
  try {
    const res = await startLearning({ cardId: props.card.id });
    record.value = res;
    startTimer();
    void refreshScrollState();
  } catch {
    // 拦截器已提示，关闭弹窗
    visible.value = false;
  } finally {
    starting.value = false;
  }
}

async function handleComplete() {
  if (!record.value || isDone.value) {
    return;
  }
  completing.value = true;
  try {
    await completeLearning({
      recordId: record.value.id,
      scrollRequired: scrollRequired.value,
      readToBottom: readToBottom.value,
    });
    message.success('已完成学习');
  } catch {
    // 拦截器已提示
  } finally {
    completing.value = false;
    visible.value = false;
  }
}

function handleClose() {
  stopTimer();
  visible.value = false;
}

watch(
  () => props.show,
  (val) => {
    if (val) {
      document.addEventListener('visibilitychange', onVisibilityChange);
      window.addEventListener('blur', onWindowBlur);
      window.addEventListener('focus', onWindowFocus);
      document.addEventListener('resize', evaluateScroll);
      openStudy();
      void refreshScrollState();
    } else {
      stopTimer();
      document.removeEventListener('visibilitychange', onVisibilityChange);
      window.removeEventListener('blur', onWindowBlur);
      window.removeEventListener('focus', onWindowFocus);
      document.removeEventListener('resize', evaluateScroll);
      // 通知父组件刷新进度与解锁态
      emit('finished');
      record.value = null;
      lostFocus.value = false;
    }
  },
);

watch(renderedContent, () => {
  if (props.show) {
    void refreshScrollState();
  }
});

onUnmounted(() => {
  stopTimer();
  document.removeEventListener('visibilitychange', onVisibilityChange);
  window.removeEventListener('blur', onWindowBlur);
  window.removeEventListener('focus', onWindowFocus);
  document.removeEventListener('resize', evaluateScroll);
});

function difficultyText(d?: string) {
  return d === 'EASY' ? '简单' : d === 'HARD' ? '困难' : '中等';
}
</script>

<template>
  <n-modal
    v-model:show="visible"
    preset="card"
    :title="card?.title || '学习卡片'"
    :style="{ width: '920px', maxWidth: '94vw' }"
    class="study-modal"
    :mask-closable="true"
    :auto-focus="false"
  >
    <div v-if="card" class="study-body">
      <div class="mb-3 flex items-center gap-2">
        <n-tag :type="card.difficulty === 'EASY' ? 'success' : card.difficulty === 'HARD' ? 'error' : 'info'" size="small">
          {{ difficultyText(card.difficulty) }}
        </n-tag>
        <span v-if="card.chapterName" class="text-sm text-gray-500">
          章节：{{ card.chapterName }}
        </span>
        <!-- 已学完提示：压缩为单行内联标签，不再占用大面积结果区块 -->
        <n-tag v-if="isDone" type="success" size="small" class="ml-1">
          已学完 · 再次打开仅可查看
        </n-tag>
      </div>

      <!-- 卡片内容（支持 Markdown / 图片），弹窗加大后给内容更大可视高度 -->
      <div
        ref="contentRef"
        class="card-content-md study-content overflow-auto whitespace-pre-wrap break-words rounded bg-gray-50 p-4 text-sm dark:bg-gray-800"
        v-html="renderedContent"
        @scroll="evaluateScroll"
      ></div>

      <!-- 进度区 -->
      <div class="mt-4">
        <div class="mb-1 flex items-center justify-between text-sm">
          <span class="font-medium">学习进度</span>
          <span class="text-gray-500">
            已学 {{ accumulated }} / 需 {{ required }} 秒（约 {{ requiredMinutes }} 分钟）
            <template v-if="!isDone && remaining > 0">
              · 剩余 {{ remaining }} 秒
            </template>
          </span>
        </div>
        <n-progress
          type="line"
          :percentage="percent"
          :height="16"
          :border-radius="8"
          indicator-placement="inside"
          :status="isDone ? 'success' : 'default'"
        />

        <n-alert v-if="!isDone && lostFocus" type="error" class="mt-3">
          窗口失去焦点，计时已暂停。学习期间请保持本窗口处于焦点状态，回到窗口后自动继续计时。
        </n-alert>

        <n-alert v-else-if="!isDone && !canComplete" type="warning" class="mt-3">
          内容较长，请向下滚动阅读至底部，之后才能完成学习。
        </n-alert>

        <n-alert v-else-if="!isDone" type="info" class="mt-3">
          保持窗口焦点且页面可见时每 5 秒自动累加学习时长；切换窗口 / 切到后台将暂停计时。达到要求时长后自动标记完成。
          <template v-if="scrollRequired && readToBottom">（已阅读到底部）</template>
        </n-alert>
      </div>

      <div class="mt-4 flex justify-end gap-2">
        <n-button :disabled="starting" @click="handleClose">关闭</n-button>
        <n-button
          v-if="!isDone"
          type="primary"
          :loading="completing"
          :disabled="!canComplete"
          @click="handleComplete"
        >
          完成学习
        </n-button>
      </div>
    </div>
  </n-modal>
</template>

<style scoped>
/* 弹窗加大：内容区获得更高的可视高度，长内容在内部滚动 */
.study-body {
  display: flex;
  flex-direction: column;
}
.study-content {
  min-height: 320px;
  max-height: 52vh;
}

.card-content-md :deep(img) {
  max-width: 100%;
  height: auto;
  border-radius: 6px;
  margin: 6px 0;
  border: 1px solid rgba(0, 0, 0, 0.06);
}
.card-content-md :deep(p) {
  margin: 0 0 6px;
}
.card-content-md :deep(ul),
.card-content-md :deep(ol) {
  padding-left: 20px;
  margin: 0 0 6px;
}
</style>
