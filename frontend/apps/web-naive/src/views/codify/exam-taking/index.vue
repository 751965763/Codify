<script setup lang="ts">
defineOptions({ name: 'ExamTakingPage' });
import { computed, onBeforeUnmount, onMounted, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { useMessage, useDialog } from 'naive-ui';
import dayjs from 'dayjs';
import {
  examApi,
  type ExamHostDTO,
} from '#/api/codify/exam';
import {
  examSessionApi,
  type ExamAnswerDTO,
  type ExamAnswerSaveRequest,
  type ExamSessionDTO,
} from '#/api/codify/exam-session';
import { hostApi, type HostDTO } from '#/api/codify/host';
import { examRecordApi } from '#/api/codify/exam-record';
import { requestClient } from '#/api/request';
import { useTerminalManagerStore, type TerminalTab } from '#/store/terminal-manager';
import { extractTerminalTranscript } from '#/utils/terminal-command';
import QuestionPane from '#/views/codify/components/QuestionPane.vue';
import TerminalPane from '#/views/codify/components/TerminalPane.vue';
import { PlayIcon, SendIcon, CheckCircleIcon } from '../icons';

const message = useMessage();
const dialog = useDialog();
const route = useRoute();
const router = useRouter();
const terminalManager = useTerminalManagerStore();

const examId = Number(route.params.examId);

// ===================== 考试状态 =====================
const pageLoading = ref(true);
const pageError = ref('');
const session = ref<ExamSessionDTO | null>(null);
const currentIndex = ref(0);
const currentPage = ref(1);
const submitting = ref(false);
let submitted = false;

/** 本地保存的客观题选择（answerId → selectedKeys） */
const selections = ref<Record<number, string[]>>({});
const answerSaveChains = new Map<number, Promise<boolean>>();
const answerSaveFailures = ref<Record<number, string>>({});

const answers = computed<ExamAnswerDTO[]>(() => session.value?.answers ?? []);
const currentAnswer = computed<ExamAnswerDTO | null>(
  () => answers.value[currentIndex.value] ?? null,
);

// ===================== 主机（EXA-04） =====================
const examHosts = ref<ExamHostDTO[]>([]);
const hostsLoading = ref(false);
/** 当前题选择的主机（上机题） */
const selectedHostId = ref<number | null>(null);
const openingTerminal = ref(false);
const currentTab = ref<TerminalTab | null>(null);

async function loadHosts() {
  hostsLoading.value = true;
  try {
    const scoped = (await examApi.listExamHosts(examId)) ?? [];
    if (scoped.length > 0) {
      examHosts.value = scoped;
    } else {
      // exam_host 为空 = 学生自选主机（与练习一致，留痕）
      const all = (await hostApi.listHosts()) ?? [];
      examHosts.value = all
        .filter((hst: HostDTO) => hst.enabled)
        .map((hst: HostDTO) => ({
          id: hst.id,
          name: hst.name,
          ip: hst.ip,
          port: hst.port,
          username: hst.username,
        }));
    }
  } catch {
    // 拦截器统一处理
  } finally {
    hostsLoading.value = false;
  }
}

const hostOptions = computed(() =>
  examHosts.value.map((hst) => ({
    label: `${hst.name ?? hst.ip}（${hst.ip}）`,
    value: hst.id,
  })),
);

// ===================== 倒计时（EXA-08） =====================
const remainingSec = ref(0);
let timer: ReturnType<typeof setInterval> | null = null;

function startCountdown() {
  if (!session.value?.deadline) return;
  const deadlineTs = dayjs(session.value.deadline).valueOf();
  const tick = () => {
    const diff = Math.floor((deadlineTs - Date.now()) / 1000);
    remainingSec.value = Math.max(diff, 0);
    if (remainingSec.value <= 0) {
      stopCountdown();
      // 时间到自动交卷（EXA-08）
      message.warning('考试时间到，正在自动交卷...');
      handleSubmit(true);
    }
  };
  tick();
  timer = setInterval(tick, 1000);
}

function stopCountdown() {
  if (timer) {
    clearInterval(timer);
    timer = null;
  }
}

const countdownText = computed(() => {
  const s = remainingSec.value;
  const h = Math.floor(s / 3600);
  const m = Math.floor((s % 3600) / 60);
  const sec = s % 60;
  return `${String(h).padStart(2, '0')}:${String(m).padStart(2, '0')}:${String(sec).padStart(2, '0')}`;
});

const countdownDanger = computed(() => remainingSec.value <= 300);

// ===================== 初始化 =====================
onMounted(async () => {
  if (!examId) {
    pageError.value = '缺少考试参数';
    pageLoading.value = false;
    return;
  }
  try {
    session.value = await examApi.enterExam(examId);
    if (session.value.status !== 'ENTERED') {
      pageError.value = session.value.status === 'AUTO_SUBMITTED'
        ? '考试已截止，答卷已自动提交'
        : '您已交卷，不能重复进入考试';
      return;
    }
    // 恢复已保存的客观题选择
    answers.value.forEach((a) => {
      if (a.answerContent) {
        try {
          const parsed = JSON.parse(a.answerContent) as { selectedKeys?: string[] };
          selections.value[a.id] = parsed.selectedKeys ?? [];
        } catch {
          selections.value[a.id] = [];
        }
      }
    });
    await loadHosts();
    startCountdown();
  } catch (e: any) {
    pageError.value = e?.message || '进入考试失败';
  } finally {
    pageLoading.value = false;
  }
});

// ===================== 题目切换 =====================
function goToQuestion(index: number) {
  if (index >= 0 && index < answers.value.length) {
    currentIndex.value = index;
    currentPage.value = 1;
    selectedHostId.value = null;
    // 恢复该题最近连接的主机 tab
    const answer = answers.value[index];
    if (!answer) return;
    const tab = terminalManager.tabs.find((t) => t.hostId != null
      && answer.answeredHosts?.includes(t.hostId));
    if (tab) {
      terminalManager.setActive(tab.key);
      currentTab.value = tab;
    } else {
      currentTab.value = null;
    }
  }
}

function saveObjective(answer: ExamAnswerDTO, keys: string[]) {
  selections.value[answer.id] = keys;
  answer.status = 'ANSWERED';
  delete answerSaveFailures.value[answer.id];
  enqueueAnswerSave(answer.id, { selectedKeys: keys });
}

function enqueueAnswerSave(
  answerId: number,
  body: ExamAnswerSaveRequest,
): Promise<boolean> {
  const previous = answerSaveChains.get(answerId) ?? Promise.resolve(true);
  const task = previous.catch(() => false).then(async () => {
    try {
      await examSessionApi.saveExamAnswer(session.value!.id, answerId, body);
      delete answerSaveFailures.value[answerId];
      return true;
    } catch {
      answerSaveFailures.value[answerId] = '保存失败，请重新选择后重试';
      return false;
    }
  });
  answerSaveChains.set(answerId, task);
  void task.then(() => {
    if (answerSaveChains.get(answerId) === task) answerSaveChains.delete(answerId);
  });
  return task;
}

async function flushAnswerSaves(): Promise<boolean> {
  const results = await Promise.all([...answerSaveChains.values()]);
  return results.every(Boolean);
}

function onToggleOption(answer: ExamAnswerDTO, key: string, checked: boolean) {
  const current = new Set(selections.value[answer.id] ?? []);
  if (checked) {
    current.add(key);
  } else {
    current.delete(key);
  }
  saveObjective(answer, [...current]);
}

// ===================== 上机题作答（EXA-04/05/11） =====================
async function openTerminal(answer: ExamAnswerDTO) {
  if (!selectedHostId.value) {
    message.warning('请先选择主机');
    return;
  }
  const hostId = selectedHostId.value;
  openingTerminal.value = true;
  try {
    // 1. 作答凭证（exam_record IN_PROGRESS，复用现有端点）
    // P1-5（重连幂等）：已有 recordId 时复用既有凭证，不重复 POST /exam-records/start，
    // 避免重复建 exam_record/practice_session 导致旧凭证脱钩
    if (!answer.recordId) {
      const record: any = await requestClient.post('/exam-records/start', {
        questionId: answer.questionId,
        hostId,
        practiceSessionId: null,
      });
      // 2. 标记已作答 + 主机留痕（EXA-05 / EXA-04）
      await examSessionApi.saveExamAnswer(session.value!.id, answer.id, {
        recordId: record?.id,
        hostIds: [hostId],
      });
      answer.recordId = record?.id;
      answer.status = 'ANSWERED';
      answer.answeredHosts = [hostId];
    } else {
      // 重连：仅保存 hostIds 留痕（PUT answers），凭证不变
      await examSessionApi.saveExamAnswer(session.value!.id, answer.id, {
        hostIds: [hostId],
      });
      answer.answeredHosts = [...(answer.answeredHosts ?? []), hostId];
    }
    // 3. 断线重连 = 重开同 hostId 终端 tab（EXA-11）：关闭该主机旧 tab 再新开
    const oldTab = terminalManager.tabs.find((t) => t.hostId === hostId);
    if (oldTab) {
      terminalManager.closeTab(oldTab.key);
    }
    const tab = terminalManager.addHostTab(hostId, session.value!.id, answer.id);
    terminalManager.setActive(tab.key);
    currentTab.value = tab;
    message.success(`已连接主机 ${hostOptions.value.find((o) => o.value === hostId)?.label ?? hostId}`);
  } catch {
    // 拦截器统一处理
  } finally {
    openingTerminal.value = false;
  }
}

// ===================== 交卷（EXA-07） =====================
function handleSubmit(auto = false) {
  if (submitted) return;
  if (!session.value) return;
  if (!auto) {
    const unanswered = answers.value.filter((a) => a.status === 'UNANSWERED').length;
    const tip = unanswered > 0
      ? `还有 ${unanswered} 题未作答，交卷后不可修改，确定交卷吗？`
      : '交卷后将锁定答卷并自动评分，确定交卷吗？';
    dialog.warning({
      title: '确认交卷',
      content: tip,
      positiveText: '确认交卷',
      negativeText: '继续作答',
      onPositiveClick: () => doSubmit(),
    });
  } else {
    doSubmit();
  }
}

/**
 * V12：交卷前上报各上机题的终端会话记录（命令+输出）。
 *
 * <p>取值优先级：仍打开的终端现抓 xterm buffer（必然是最新）→
 * store 里标签关闭时留下的快照。上传失败静默（不影响交卷主流程）。
 */
async function uploadTranscripts() {
  for (const a of answers.value) {
    if (a.questionType !== 'HANDS_ON' || !a.recordId) continue;
    const hostId = a.answeredHosts?.[a.answeredHosts.length - 1];
    if (!hostId) continue;
    const liveTab = terminalManager.tabs.find((t) => t.hostId === hostId && t.term);
    let text = '';
    if (liveTab?.term) {
      try {
        text = extractTerminalTranscript(liveTab.term);
      } catch {
        text = '';
      }
    }
    if (!text.trim()) {
      text = terminalManager.transcripts[String(hostId)] ?? '';
    }
    if (!text.trim()) continue;
    try {
      await examRecordApi.saveExamRecordTranscript(a.recordId, text);
    } catch {
      // 拦截器统一处理；会话记录缺失仅影响批阅辅助信息
    }
  }
}

async function doSubmit() {
  submitting.value = true;
  try {
    if (!(await flushAnswerSaves())) {
      message.error('仍有答案未保存，请重新选择失败题目后再交卷');
      return;
    }
    await uploadTranscripts();
    await examSessionApi.submitExamSession(session.value!.id);
    submitted = true;
    stopCountdown();
    message.success('交卷成功，答卷已锁定');
    router.replace('/my-exam');
  } catch {
    // 拦截器统一处理
  } finally {
    submitting.value = false;
  }
}

onBeforeUnmount(() => {
  stopCountdown();
  // 关闭本页打开的终端
  if (currentTab.value) {
    terminalManager.closeTab(currentTab.value.key);
  }
});
</script>

<template>
  <div class="flex h-full flex-col">
    <!-- 加载中 -->
    <div v-if="pageLoading" class="flex flex-1 items-center justify-center">
      <n-spin tip="正在进入考试..." />
    </div>

    <!-- 错误 -->
    <div v-else-if="pageError" class="flex flex-1 items-center justify-center">
      <n-result status="error" :title="pageError">
        <template #extra>
          <n-button @click="router.replace('/my-exam')">返回考试列表</n-button>
        </template>
      </n-result>
    </div>

    <template v-else-if="session">
      <!-- 顶部：考试信息 + 倒计时 -->
      <div
        class="flex flex-wrap items-center justify-between gap-3 border-b border-gray-200 bg-white px-4 py-2"
      >
        <div class="flex items-center gap-3">
          <span class="font-medium">{{ session.examName }}</span>
          <n-tag size="small">总分 {{ session.examTotalScore ?? '—' }}</n-tag>
          <span class="text-xs text-gray-400">
            截止 {{ session.deadline ? dayjs(session.deadline).format('MM-DD HH:mm:ss') : '—' }}
          </span>
        </div>
        <div class="flex items-center gap-3">
          <span
            class="font-mono text-lg font-bold"
            :class="countdownDanger ? 'text-red-500' : 'text-gray-700'"
          >
            {{ countdownText }}
          </span>
          <n-button type="primary" :loading="submitting" @click="handleSubmit(false)">
            <template #icon><n-icon><SendIcon /></n-icon></template>
            交卷
          </n-button>
        </div>
      </div>

      <!-- 主体左右分栏 -->
      <div class="flex flex-1 overflow-hidden">
        <!-- 左侧：题目导航 + 题目区 -->
        <div class="flex w-[40%] min-w-[360px] flex-col p-3">
          <!-- 题目导航 -->
          <div class="mb-2 flex flex-wrap items-center gap-1.5">
            <n-button
              v-for="(a, i) in answers"
              :key="a.id"
              size="small"
              :type="i === currentIndex ? 'primary' : 'default'"
              @click="goToQuestion(i)"
            >
              <template #icon>
                <n-icon v-if="a.status !== 'UNANSWERED'" color="#22c55e">
                  <CheckCircleIcon />
                </n-icon>
              </template>
              {{ i + 1 }}
            </n-button>
          </div>

          <n-card size="small" class="flex flex-1 flex-col overflow-hidden">
            <template #header>
              <div class="flex items-center justify-between">
                <span class="font-medium">
                  第 {{ currentIndex + 1 }} / {{ answers.length }} 题
                </span>
                <div class="flex items-center gap-2">
                  <n-tag size="small" :type="currentAnswer?.questionType === 'OBJECTIVE' ? 'info' : 'default'">
                    {{ currentAnswer?.questionType === 'OBJECTIVE' ? '客观题' : '上机题' }}
                  </n-tag>
                  <n-tag
                    v-if="currentAnswer && answerSaveFailures[currentAnswer.id]"
                    size="tiny"
                    type="error"
                  >
                    保存失败
                  </n-tag>
                  <n-tag
                    v-else
                    size="small"
                    :type="currentAnswer && currentAnswer.status !== 'UNANSWERED' ? 'success' : 'warning'"
                  >
                    {{ currentAnswer?.status === 'UNANSWERED' ? '未作答' : '已作答' }}
                  </n-tag>
                  <span class="text-xs text-gray-400">
                    {{ currentAnswer?.score ?? 0 }} 分
                  </span>
                </div>
              </div>
            </template>

            <!-- 客观题 -->
            <div v-if="currentAnswer?.questionType === 'OBJECTIVE'" class="flex-1 overflow-auto p-2">
              <p class="mb-3 whitespace-pre-wrap break-all text-sm">
                {{ currentAnswer.objectiveStem || currentAnswer.questionTitle || '—' }}
              </p>
              <div class="flex flex-col gap-2">
                <n-checkbox
                  v-for="opt in currentAnswer.objectiveOptions ?? []"
                  :key="opt.key"
                  :checked="(selections[currentAnswer.id] ?? []).includes(opt.key)"
                  @update:checked="(v: boolean) => onToggleOption(currentAnswer!, opt.key, v)"
                >
                  <span class="font-mono">{{ opt.key }}.</span> {{ opt.text }}
                </n-checkbox>
              </div>
              <div class="mt-3 text-xs text-gray-400">
                选择即自动保存（可修改，交卷时判分）
              </div>
            </div>

            <!-- 上机题 -->
            <div v-else-if="currentAnswer" class="flex flex-1 flex-col overflow-hidden">
              <QuestionPane
                :title="currentAnswer.questionTitle || ''"
                :current-page="currentPage"
                @page-change="currentPage = $event"
              />
              <div class="flex flex-wrap items-center gap-2 border-t border-gray-100 px-2 py-2">
                <n-select
                  v-model:value="selectedHostId"
                  :options="hostOptions"
                  :loading="hostsLoading"
                  placeholder="选择主机"
                  size="small"
                  style="width: 220px"
                />
                <n-button
                  size="small"
                  type="primary"
                  :loading="openingTerminal"
                  @click="openTerminal(currentAnswer)"
                >
                  <template #icon><n-icon><PlayIcon /></n-icon></template>
                  {{ currentAnswer.recordId ? '重连终端' : '打开终端' }}
                </n-button>
                <span class="text-xs text-gray-400">
                  本题分值 {{ currentAnswer.score ?? 0 }}；作答凭证 #{{ currentAnswer.recordId ?? '未创建' }}
                </span>
              </div>
            </div>
          </n-card>
        </div>

        <!-- 右侧：终端 -->
        <div class="flex w-[60%] flex-col overflow-hidden">
          <div
            class="flex items-center justify-between border-b border-gray-200 bg-gray-50 px-3 py-1.5"
          >
            <span class="text-xs text-gray-500">
              终端 - 主机 #{{ currentTab?.hostId ?? '—' }}
              <n-badge
                :type="currentTab?.status === 'connected' ? 'success' : 'info'"
                :value="currentTab?.status === 'connected' ? '已连接' : '连接中'"
                class="ml-2"
              />
            </span>
          </div>
          <div class="flex-1 overflow-hidden" style="min-height: 300px">
            <TerminalPane v-if="currentTab" :tab="currentTab" />
            <div v-else class="flex h-full items-center justify-center text-gray-400">
              在左侧选择主机并点击「打开终端」开始上机作答
            </div>
          </div>
        </div>
      </div>
    </template>
  </div>
</template>
