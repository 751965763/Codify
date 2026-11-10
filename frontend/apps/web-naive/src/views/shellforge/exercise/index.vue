<script setup lang="ts">
defineOptions({ name: 'ExerciseIndex' });
import { onBeforeUnmount, onMounted, ref, computed } from 'vue';
import { useRoute, useRouter } from 'vue-router';
// NIcon 由 vite.config.ts 中的 NaiveUiResolver 在模板 <n-icon> 处自动解析
import { useMessage, useDialog } from 'naive-ui';
import type { Terminal } from '@xterm/xterm';
import { requestClient } from '#/api/request';
import { examRecordApi } from '#/api/shellforge/exam-record';
import {
  examQuestionApi,
} from '#/api/shellforge/exam-question';
import {
  examGradeApi,
  type GradeResultDTO,
  type AiGradeResultDTO,
} from '#/api/shellforge/exam-grade';
import { quickCommandApi, quickCommandGroupApi, type QuickCommandDTO, type QuickCommandGroupDTO } from '#/api/shellforge/quick-command';
import {
  extractTerminalCommands,
  extractTerminalTranscript,
} from '#/utils/terminal-command';
import { useExerciseStore } from '#/store/exercise';
import {
  useTerminalManagerStore,
  type TerminalTab,
} from '#/store/terminal-manager';
import QuestionPane from '#/views/shellforge/components/QuestionPane.vue';
import TerminalPane from '#/views/shellforge/components/TerminalPane.vue';
import GradeResultModal from '#/views/shellforge/components/GradeResultModal.vue';
import { PlayIcon, LoadingIcon, CheckCircleIcon, SendIcon } from '../icons';

const message = useMessage();
const dialog = useDialog();
const route = useRoute();
const router = useRouter();
const exerciseStore = useExerciseStore();
const terminalManager = useTerminalManagerStore();

const questionId = Number(route.params.questionId);
const hostId = Number(route.query.hostId);

// ===================== 题目 =====================
const questionTitle = ref('');
const questionName = ref('');
const currentPage = ref(1);
const recommendedGroupId = ref<number | null>(null);

// ===================== 终端 =====================
const currentTab = ref<TerminalTab | null>(null);

// ===================== 快速命令 =====================
const quickCommands = ref<QuickCommandDTO[]>([]);
const quickCommandsLoading = ref(false);

// ===================== 快速命令分组筛选 =====================
const commandGroups = ref<QuickCommandGroupDTO[]>([]);
const selectedCommandGroupId = ref<number | null>(null);

const groupSelectOptions = computed(() =>
  commandGroups.value.map((g) => ({ label: g.name, value: g.id })),
);

async function loadCommandGroups() {
  try {
    commandGroups.value = (await quickCommandGroupApi.listQuickCommandGroups()) ?? [];
  } catch {
    // ignore
  }
}

/** 根据选中分组或推荐分组加载快速命令 */
async function loadQuickCommands() {
  quickCommandsLoading.value = true;
  try {
    const groupId = selectedCommandGroupId.value ?? recommendedGroupId.value;
    if (!groupId) {
      quickCommands.value = [];
      return;
    }
    const res: any = await quickCommandApi.pageQuickCommands({
      groupId,
      current: 1,
      size: 100,
    });
    quickCommands.value = (res?.records ?? []).filter(
      (c: QuickCommandDTO) => c.status === 1,
    );
  } catch {
    // 快速命令加载失败不影响主流程
  } finally {
    quickCommandsLoading.value = false;
  }
}

function onGroupFilterChange(val: number | null) {
  selectedCommandGroupId.value = val;
  loadQuickCommands();
}

// ===================== 页面状态 =====================
const pageLoading = ref(true);
const pageError = ref('');

// ===================== 评分 =====================
const submitting = ref(false);
const gradeResult = ref<GradeResultDTO | null>(null);
const gradeModalVisible = ref(false);

// ===================== AI 评分（V7 新增） =====================
const aiGrading = ref(false);
const aiGradeResult = ref<AiGradeResultDTO | null>(null);

// ===================== 初始化 =====================
onMounted(async () => {
  if (!questionId || !hostId) {
    pageError.value = '缺少题目或主机参数，请从练习列表进入';
    pageLoading.value = false;
    return;
  }

  try {
    // 1. 加载题目详情
    const q: any = await examQuestionApi.getExamQuestion(questionId);
    questionTitle.value = q?.title ?? '';
    questionName.value = q?.name ?? '';
    recommendedGroupId.value = q?.recommendedGroupId ?? null;

    // 2. 创建练习记录（IN_PROGRESS）
    const record: any = await requestClient.post('/exam-records/start', {
      questionId,
      hostId,
      practiceSessionId: null,
    });
    exerciseStore.startExercise(questionId, hostId);
    exerciseStore.setExamRecordId(record?.id ?? 0);

    // 3. 建立终端连接（复用 V4 TerminalPane）
    const tab = terminalManager.addHostTab(hostId);
    terminalManager.setActive(tab.key);
    currentTab.value = tab;

    // 4. 加载命令分组和快速命令
    await loadCommandGroups();
    if (recommendedGroupId.value) {
      selectedCommandGroupId.value = recommendedGroupId.value;
    }
    await loadQuickCommands();
  } catch (e: any) {
    pageError.value = e?.message || '页面加���失败';
  } finally {
    pageLoading.value = false;
  }
});

// ===================== 提交评分 =====================
async function handleSubmit() {
  if (exerciseStore.status === 'graded') {
    message.info('练习已提交并评分');
    return;
  }
  if (!exerciseStore.examRecordId) {
    message.warning('练习记录尚未创建，请刷新重试');
    return;
  }

  dialog.warning({
    title: '确认提交练习',
    content: '提交后将根据您的命令执行记录自动评分，确定要提交吗？',
    positiveText: '提交评分',
    negativeText: '继续练习',
    onPositiveClick: async () => {
      submitting.value = true;
      exerciseStore.setSubmitting();
      try {
        const term = currentTab.value?.term as Terminal | undefined;
        const commands = term ? extractTerminalCommands(term) : [];
        const result = await examGradeApi.submitGrade({
          examRecordId: exerciseStore.examRecordId,
          commands,
        });
        gradeResult.value = result;
        gradeModalVisible.value = true;
        exerciseStore.setGraded();
      } catch {
        // 拦截器已统一处理
      } finally {
        submitting.value = false;
      }
    },
  });
}

// ===================== AI 评分（V7 新增） =====================
async function handleAIGrade() {
  if (!exerciseStore.examRecordId) {
    message.warning('练习记录尚未创建');
    return;
  }

  // 如果尚未进行原有评分，先提交评分
  if (!gradeResult.value && exerciseStore.status !== 'graded') {
    try {
      const result = await examGradeApi.submitGrade({
        examRecordId: exerciseStore.examRecordId,
      });
      gradeResult.value = result;
      exerciseStore.setGraded();
    } catch {
      message.warning('原有评分失败，但仍可尝试 AI 评分');
    }
  }

  aiGrading.value = true;
  aiGradeResult.value = null;
  try {
    const result = await examGradeApi.submitAIGrade({
      examRecordId: exerciseStore.examRecordId,
    });
    aiGradeResult.value = result;
    // 确保弹窗已打开
    if (!gradeModalVisible.value) {
      gradeModalVisible.value = true;
    }
  } catch {
    message.error('AI 评分请求失败');
  } finally {
    aiGrading.value = false;
  }
}

// ===================== 快速命令执行 =====================
function executeQuickCommand(cmd: QuickCommandDTO) {
  if (!cmd.content) return;
  terminalManager.sendToActive(cmd.content);
  message.success(`已执行：${cmd.name}`);
}

// ===================== 页面清理 =====================
onBeforeUnmount(() => {
  // 关闭当前终端标签
  if (currentTab.value) {
    terminalManager.closeTab(currentTab.value.key);
  }
});

// ===================== V14 完成练习（提交凭证并结束记录） =====================
const finishVisible = ref(false);
const finishing = ref(false);
const uploading = ref(false);
const screenshotUrls = ref<string[]>([]);
const commandOutput = ref('');
const fileInputRef = ref<HTMLInputElement | null>(null);

/** 打开弹窗：命令行结果为空时尝试自动抓取终端全文 */
function openFinishDialog() {
  if (!commandOutput.value) {
    try {
      const term = currentTab.value?.term as Terminal | undefined;
      if (term) commandOutput.value = extractTerminalTranscript(term);
    } catch {
      // 终端可能已释放，忽略，留待手动粘贴
    }
  }
  finishVisible.value = true;
}

/** 触发隐藏的原生文件选择框 */
function triggerFilePick() {
  fileInputRef.value?.click();
}

/** 选择截图并逐个上传（最多 3 张、单张 ≤10MB、仅图片） */
async function onFileChange(e: Event) {
  const input = e.target as HTMLInputElement;
  const files = Array.from(input.files ?? []);
  if (!files.length) return;

  let remaining = 3 - screenshotUrls.value.length;
  if (remaining <= 0) {
    message.warning('最多只能上传 3 张截图');
    input.value = '';
    return;
  }

  uploading.value = true;
  try {
    for (const file of files) {
      if (remaining <= 0) break;
      if (!file.type.startsWith('image/')) {
        message.warning(`${file.name} 不是图片文件，已跳过`);
        continue;
      }
      if (file.size > 10 * 1024 * 1024) {
        message.warning(`${file.name} 超过 10MB，已跳过`);
        continue;
      }
      try {
        const res: any = await requestClient.upload('/upload', { file });
        // requestClient 为 responseReturn:'data'，兼容多层 data 兜底
        const url =
          res?.url ??
          res?.data?.url ??
          res?.data?.data?.url ??
          (typeof res === 'string' ? res : null);
        if (url) {
          screenshotUrls.value.push(String(url));
          remaining--;
        } else {
          message.error(`${file.name} 上传失败：未获取到图片地址`);
        }
      } catch {
        // 单张失败不中断后续
        message.error(`${file.name} 上传失败`);
      }
    }
  } finally {
    uploading.value = false;
    // 允许重复选择同一文件也能触发 change
    input.value = '';
  }
}

function removeScreenshot(index: number) {
  screenshotUrls.value.splice(index, 1);
}

/** 重新抓取终端全文覆盖命令行结果 */
function refreshTerminalOutput() {
  try {
    const term = currentTab.value?.term as Terminal | undefined;
    if (term) {
      commandOutput.value = extractTerminalTranscript(term);
    } else {
      message.warning('终端内容不可用，请手动粘贴结果');
    }
  } catch {
    message.warning('终端内容不可用，请手动粘贴结果');
  }
}

/** 确认完成：提交凭证 → 结束记录 → 关闭终端 → 返回列表 */
async function confirmFinish() {
  if (!screenshotUrls.value.length && !commandOutput.value.trim()) {
    message.warning('请至少提交一张截图或命令行结果');
    return;
  }
  if (!exerciseStore.examRecordId) {
    message.warning('练习记录尚未创建，请刷新重试');
    return;
  }

  finishing.value = true;
  try {
    // 后端 commandOutput 上限 400000 字符，保留尾部最近结果，避免超长被校验拒绝
    const output = commandOutput.value.slice(-400_000);
    await examRecordApi.finishPractice(exerciseStore.examRecordId, {
      screenshots: screenshotUrls.value,
      commandOutput: output,
    });
    message.success('练习已完成，凭证已提交');
    finishVisible.value = false;
    exerciseStore.setFinished();
    // 主动关闭终端并置空，避免 onBeforeUnmount 二次 closeTab
    if (currentTab.value) {
      terminalManager.closeTab(currentTab.value.key);
      currentTab.value = null;
    }
    router.back();
  } catch {
    // 拦截器已统一处理；失败时不执行任何成功逻辑
  } finally {
    finishing.value = false;
  }
}
</script>

<template>
  <div class="flex h-full flex-col">
    <!-- 加载中 -->
    <div v-if="pageLoading" class="flex flex-1 items-center justify-center">
      <n-spin tip="正在加载练习环境..." />
    </div>

    <!-- 错误 -->
    <div v-else-if="pageError" class="flex flex-1 items-center justify-center">
      <n-result status="error" :title="pageError">
        <template #extra>
          <n-button @click="router.back()">返回</n-button>
        </template>
      </n-result>
    </div>

    <!-- 正常内容 -->
    <template v-else>
      <!-- 主体左右分栏 -->
      <div class="flex flex-1 overflow-hidden">
        <!-- 左侧：题目区 (40%) - 卡片样式 -->
        <div class="flex w-[40%] min-w-[360px] flex-col p-3">
          <n-card size="small" class="flex flex-1 flex-col overflow-hidden">
            <template #header>
              <div class="flex items-center justify-between">
                <span class="font-medium">题目</span>
                <span v-if="questionName" class="text-xs text-gray-500">{{ questionName }}</span>
              </div>
            </template>
            <QuestionPane
              :title="questionTitle"
              :current-page="currentPage"
              @page-change="currentPage = $event"
            />
          </n-card>
        </div>

        <!-- 右侧：终端 + 快速命令 (60%) -->
        <div class="flex w-[60%] flex-col overflow-hidden">
          <!-- 终端区 -->
          <div class="flex flex-1 flex-col overflow-hidden">
            <div
              class="flex items-center justify-between border-b border-gray-200 bg-gray-50 px-3 py-1.5"
            >
              <span class="text-xs text-gray-500">
                终端 - 主机 #{{ hostId }}
                <n-badge
                  :type="currentTab?.status === 'connected' ? 'success' : 'info'"
                  :value="currentTab?.status === 'connected' ? '已连接' : '连接中'"
                  class="ml-2"
                />
              </span>
            </div>
            <div class="flex-1 overflow-hidden" style="min-height: 300px">
              <TerminalPane v-if="currentTab" :tab="currentTab" />
            </div>
          </div>

          <!-- 快速命令面板 -->
          <div
            class="border-t border-gray-200 bg-gray-50"
          >
            <div class="flex items-center gap-2 px-3 py-2">
              <span class="mr-1 shrink-0 text-xs font-medium text-gray-500">
                快速命令
              </span>
              <n-select
                v-model:value="selectedCommandGroupId"
                :options="groupSelectOptions"
                placeholder="选择命令分组"
                clearable
                size="small"
                style="width: 180px"
                @update:value="onGroupFilterChange"
              />
              <n-spin v-if="quickCommandsLoading" size="small" />
              <template v-else>
                <div class="flex items-center gap-1.5 overflow-x-auto">
                  <n-button
                    v-for="cmd in quickCommands"
                    :key="cmd.id"
                    size="small"
                    :disabled="currentTab?.status !== 'connected'"
                    @click="executeQuickCommand(cmd)"
                  >
                    <template #icon><n-icon><PlayIcon /></n-icon></template>
                    {{ cmd.name }}
                  </n-button>
                </div>
              </template>
            </div>
          </div>
        </div>
      </div>

      <!-- 底部提交栏 -->
      <div
        class="flex items-center justify-between border-t border-gray-200 bg-white px-4 py-3"
      >
        <div class="flex items-center gap-3">
          <!-- 练习状态 -->
          <n-tag v-if="exerciseStore.status === 'practicing'" type="info">
            <template #icon><n-icon><LoadingIcon /></n-icon></template>
            练习中...
          </n-tag>
          <n-tag v-else-if="exerciseStore.status === 'submitting'" type="warning">
            <template #icon><n-icon><LoadingIcon /></n-icon></template>
            评分中...
          </n-tag>
          <n-tag v-else-if="exerciseStore.status === 'graded'" type="success">
            <template #icon><n-icon><CheckCircleIcon /></n-icon></template>
            已评分
          </n-tag>
          <n-tag v-else-if="exerciseStore.status === 'finished'" type="success">
            <template #icon><n-icon><CheckCircleIcon /></n-icon></template>
            已完成
          </n-tag>
          <span v-else class="text-sm text-gray-400">准备中...</span>

          <!-- 记录 ID（调试用） -->
          <span
            v-if="exerciseStore.examRecordId"
            class="text-xs text-gray-400"
          >
            记录 #{{ exerciseStore.examRecordId }}
          </span>
        </div>

        <div class="flex items-center gap-3">
          <n-button @click="router.back()">返回列表</n-button>
          <!-- 教师/管理者可用的自动评分入口，降为次要按钮（学生不可见） -->
          <n-button
            v-access="'exam:grade'"
            :loading="submitting"
            :disabled="exerciseStore.status === 'graded'"
            @click="handleSubmit"
          >
            <template #icon><n-icon><SendIcon /></n-icon></template>
            {{ exerciseStore.status === 'graded' ? '已提交' : '提交评分' }}
          </n-button>
          <!-- 学生主 CTA：不设 v-access（学生角色无 exam:grade），后端 /finish 仅需登录 -->
          <n-button
            type="primary"
            :disabled="exerciseStore.status === 'finished'"
            @click="openFinishDialog"
          >
            <template #icon><n-icon><CheckCircleIcon /></n-icon></template>
            {{ exerciseStore.status === 'finished' ? '已完成' : '完成练习' }}
          </n-button>
        </div>
      </div>

      <!-- 评分结果弹窗 -->
      <GradeResultModal
        :visible="gradeModalVisible"
        :result="gradeResult"
        :ai-result="aiGradeResult"
        :ai-grading="aiGrading"
        @close="gradeModalVisible = false"
        @ai-grade="handleAIGrade"
      />

      <!-- V14 完成练习弹窗 -->
      <n-modal
        v-model:show="finishVisible"
        preset="card"
        title="完成练习"
        :style="{ width: '680px' }"
        :mask-closable="false"
      >
        <div class="mb-3 text-sm text-gray-500">
          提交完成后将结束本次练习并退出；请至少提交一张截图或命令行结果，也可二者都提交。
        </div>

        <!-- 截图区 -->
        <div class="mb-4">
          <div class="mb-2 flex items-center justify-between">
            <span class="text-sm font-medium">练习截图</span>
            <n-button
              size="small"
              :loading="uploading"
              :disabled="screenshotUrls.length >= 3"
              @click="triggerFilePick"
            >
              上传截图
            </n-button>
          </div>
          <input
            ref="fileInputRef"
            type="file"
            accept="image/*"
            multiple
            class="hidden"
            style="display: none"
            @change="onFileChange"
          />
          <div v-if="screenshotUrls.length" class="flex flex-wrap gap-2">
            <div
              v-for="(u, index) in screenshotUrls"
              :key="index"
              class="relative"
            >
              <img :src="u" class="h-20 w-20 rounded object-cover" />
              <n-button
                size="tiny"
                tertiary
                class="absolute right-0 top-0"
                @click="removeScreenshot(index)"
              >
                删除
              </n-button>
            </div>
          </div>
          <div class="mt-1 text-xs text-gray-400">
            最多 3 张，单张不超过 10MB（支持 png/jpg/gif/webp/bmp/svg）
          </div>
        </div>

        <!-- 命令行结果区 -->
        <div>
          <div class="mb-2 flex items-center justify-between">
            <span class="text-sm font-medium">命令行运行结果</span>
            <n-button size="tiny" @click="refreshTerminalOutput">
              重新抓取终端
            </n-button>
          </div>
          <n-input
            v-model:value="commandOutput"
            type="textarea"
            :autosize="{ minRows: 6, maxRows: 14 }"
            placeholder="可粘贴或编辑终端中的命令与运行结果"
          />
        </div>

        <template #footer>
          <div class="flex justify-end gap-2">
            <n-button @click="finishVisible = false">取消</n-button>
            <n-button
              type="primary"
              :loading="finishing"
              :disabled="uploading"
              @click="confirmFinish"
            >
              确认完成
            </n-button>
          </div>
        </template>
      </n-modal>
    </template>
  </div>
</template>
