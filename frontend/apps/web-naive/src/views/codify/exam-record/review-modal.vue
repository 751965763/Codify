<script setup lang="ts">
defineOptions({ name: 'ExamRecordReviewModal' });
import { computed, ref, watch } from 'vue';
import { useMessage } from 'naive-ui';
import {
  adjustExamRecordScore,
  getExamRecordDetail,
  type ExamRecordDTO,
} from '#/api/codify/exam-record';
import PracticeCodeViewer from './components/PracticeCodeViewer.vue';

const props = defineProps<{
  visible: boolean;
  record: ExamRecordDTO | null;
}>();

const emit = defineEmits<{
  (e: 'update:visible', value: boolean): void;
  (e: 'success'): void;
}>();

const message = useMessage();

// ===================== 数据加载 =====================
const loading = ref(false);
const detail = ref<ExamRecordDTO | null>(null);

watch(
  () => props.visible,
  (visible) => {
    if (!visible || !props.record) return;
    reviewScore.value = props.record.manualScore ?? props.record.score ?? null;
    reviewComment.value = props.record.adjustComment ?? '';
    fetchData();
  },
);

async function fetchData() {
  if (!props.record) return;
  loading.value = true;
  detail.value = null;
  try {
    // 仅取详情（截图等），终端会话/运行结果两个标签页已下线，不再请求转录
    detail.value = (await getExamRecordDetail(props.record.id)) ?? null;
  } catch {
    // 拦截器统一提示，内容区显示空态
  } finally {
    loading.value = false;
  }
}

// ===================== 展示数据 =====================
const screenshots = computed(() =>
  (detail.value?.submitScreenshot ?? '').split(',').filter(Boolean),
);

/**
 * 底部紧凑元信息：仅保留批阅需要的字段（主机、状态已移除），
 * 单行/两行折排，尽量少占纵向空间。
 */
const metaItems = computed(() => [
  {
    label: '题目',
    value:
      props.record?.questionName || props.record?.questionTitle || '—',
  },
  {
    label: '学生',
    value: props.record?.userRealName || props.record?.username || '—',
  },
  { label: '组织', value: props.record?.orgName || '—' },
  { label: '自动评分原始分', value: props.record?.score ?? '—' },
  { label: 'AI 建议分', value: props.record?.aiScore ?? '—' },
  {
    label: '当前最终分',
    value: props.record?.manualScore ?? props.record?.score ?? '—',
  },
]);

// ===================== 批阅提交 =====================
const reviewScore = ref<number | null>(null);
const reviewComment = ref('');
const submitting = ref(false);

function close() {
  emit('update:visible', false);
}

async function handleSubmit() {
  if (!props.record) return;
  if (reviewScore.value == null) {
    message.warning('请输入分数');
    return;
  }
  submitting.value = true;
  try {
    await adjustExamRecordScore(props.record.id, {
      newScore: reviewScore.value,
      comment: reviewComment.value || undefined,
    });
    message.success('批阅完成（已留痕）');
    emit('success');
    close();
  } catch {
    // 拦截器统一处理
  } finally {
    submitting.value = false;
  }
}
</script>

<template>
  <n-modal
    :show="visible"
    preset="card"
    title="批阅练习"
    :style="{ width: 'min(1320px, 96vw)' }"
    :mask-closable="false"
    @update:show="(v: boolean) => emit('update:visible', v)"
  >
    <n-spin :show="loading">
      <n-empty
        v-if="!loading && !detail"
        description="未加载到练习记录"
        class="my-8"
      />
      <template v-else>
        <div class="flex max-h-[74vh] flex-col gap-4 overflow-auto pr-1">
          <!-- 1. 提交代码与预览：唯一的内容区（终端会话 / 运行结果标签页已移除） -->
          <section>
            <div class="mb-2 flex flex-wrap items-baseline justify-between gap-2">
              <h4 class="text-sm font-medium">提交代码与预览</h4>
              <span class="text-xs text-muted-foreground">
                左侧切换文件，分栏模式可对照代码与页面效果
              </span>
            </div>
            <n-alert
              v-if="record && !record.snapshotId"
              type="warning"
              :show-icon="false"
              class="mb-2"
            >
              该练习尚未提交，下方展示的是练习工作区的当前代码；学生提交后这里显示提交快照。
            </n-alert>
            <PracticeCodeViewer
              v-if="record?.id"
              :record-id="record.id"
              height="min(560px, 46vh)"
              empty-description="该练习工作区暂无代码文件"
            />
          </section>

          <!-- 2. 截图与批阅并排，压缩纵向占用 -->
          <section class="grid grid-cols-1 gap-4 lg:grid-cols-[minmax(0,1fr)_380px]">
            <div>
              <h4 class="mb-2 text-sm font-medium">学生提交截图</h4>
              <div v-if="screenshots.length > 0" class="flex flex-wrap gap-3">
                <n-image
                  v-for="(img, i) in screenshots"
                  :key="i"
                  :src="img"
                  width="140"
                  height="90"
                  object-fit="cover"
                  preview
                  class="rounded-md"
                />
              </div>
              <div v-else class="text-xs text-muted-foreground">未提交截图</div>
            </div>

            <div>
              <h4 class="mb-2 text-sm font-medium">批阅</h4>
              <n-form label-placement="top" :show-feedback="false">
                <n-form-item label="最终得分" required>
                  <n-input-number
                    v-model:value="reviewScore"
                    :min="0"
                    :max="100"
                    placeholder="请输入"
                    class="w-full"
                  />
                </n-form-item>
                <n-form-item label="评语/评价" class="mt-3">
                  <n-input
                    v-model:value="reviewComment"
                    type="textarea"
                    :autosize="{ minRows: 3, maxRows: 5 }"
                    placeholder="填写评语，学生可在批阅结果中看到"
                  />
                </n-form-item>
              </n-form>
            </div>
          </section>

          <!-- 3. 底部紧凑元信息（主机、状态已删除） -->
          <div
            class="rounded-lg border border-gray-200 px-3 py-2 dark:border-gray-700"
          >
            <dl
              class="flex flex-wrap items-baseline gap-x-6 gap-y-1 text-xs leading-5"
            >
              <div
                v-for="item in metaItems"
                :key="item.label"
                class="flex items-baseline gap-1"
              >
                <dt class="text-muted-foreground">{{ item.label }}</dt>
                <dd class="truncate font-medium" :title="String(item.value)">
                  {{ item.value }}
                </dd>
              </div>
            </dl>
          </div>
        </div>
      </template>
    </n-spin>

    <template #action>
      <div class="flex w-full items-center justify-between gap-3">
        <div class="text-xs text-muted-foreground">
          批阅写入 manual_score 并留痕，自动评分原始分保留不受影响。
        </div>
        <div class="flex shrink-0 gap-2">
          <n-button @click="close">取消</n-button>
          <n-button type="primary" :loading="submitting" @click="handleSubmit">
            确认批阅
          </n-button>
        </div>
      </div>
    </template>
  </n-modal>
</template>