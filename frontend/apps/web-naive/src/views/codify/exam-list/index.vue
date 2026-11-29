<script setup lang="ts">
defineOptions({ name: 'ExamList' });
import { computed, h, ref, resolveDirective, withDirectives } from 'vue';
import { useRouter } from 'vue-router';
import { NButton, NIcon, NTag, NTooltip, useMessage, useThemeVars } from 'naive-ui';
import {
  examQuestionApi,
  type ExamQuestionDTO,
  type ExamChapterVO,
} from '#/api/codify/exam-question';
import { examRecordApi } from '#/api/codify/exam-record';
import { courseApi, type CourseApi } from '#/api/codify/course';
import { hostApi, type HostDTO } from '#/api/codify/host';
import {
  CodeIcon,
  LockIcon,
  CheckCircleIcon,
  TerminalIcon,
} from '../icons';

const router = useRouter();
const message = useMessage();
const accessDirective = resolveDirective('access');

// ===================== 练习课程（代码练习工作区按 用户+课程 唯一） =====================
const COURSE_STORAGE_KEY = 'codify-practice-course-id';
const courses = ref<CourseApi.CourseDTO[]>([]);
const courseId = ref<number | undefined>(
  Number(localStorage.getItem(COURSE_STORAGE_KEY)) || undefined,
);
const courseOptions = computed(() =>
  courses.value.map((c) => ({ label: `${c.name}（${c.code}）`, value: c.id })),
);

async function loadCourses() {
  try {
    courses.value = (await courseApi.listVisibleCourses()) ?? [];
    if (!courseId.value && courses.value.length > 0) {
      courseId.value = courses.value[0]!.id;
      localStorage.setItem(COURSE_STORAGE_KEY, String(courseId.value));
    }
  } catch {
    // 拦截器统一处理
  }
}

function onCourseChange(val: number) {
  courseId.value = val;
  localStorage.setItem(COURSE_STORAGE_KEY, String(val));
}

// 统计卡片主题变量：naive 的 --n-* CSS 变量只挂在组件根元素上，
// 普通 div 取不到，会回退到硬编码白色；这里用 useThemeVars 显式注入，跟随亮/暗主题。
const themeVars = useThemeVars();
const statCardVars = computed(() => ({
  '--sf-stat-bg': themeVars.value.cardColor,
  '--sf-stat-border': themeVars.value.dividerColor,
  '--sf-stat-text3': themeVars.value.textColor3,
}));

// ===================== 章节分组数据 =====================
const loading = ref(false);
const chapters = ref<ExamChapterVO[]>([]);

async function loadData() {
  loading.value = true;
  try {
    const res: any = await examQuestionApi.listOnlineByChapter();
    chapters.value = res ?? [];
  } catch {
    // 拦截器统一处理
  } finally {
    loading.value = false;
  }
}

// ===================== 汇总统计 =====================
const summary = computed(() => {
  const totalQuestions = chapters.value.reduce(
    (sum, ch) => sum + (ch.totalQuestions || 0),
    0,
  );
  const completedQuestions = chapters.value.reduce(
    (sum, ch) => sum + (ch.completedQuestions || 0),
    0,
  );
  const totalChapters = chapters.value.length;
  const completedChapters = chapters.value.filter(
    (ch) => ch.totalQuestions > 0 && ch.completedQuestions >= ch.totalQuestions,
  ).length;
  const percent =
    totalQuestions > 0
      ? Math.round((completedQuestions / totalQuestions) * 100)
      : 0;
  return {
    totalQuestions,
    completedQuestions,
    totalChapters,
    completedChapters,
    percent,
  };
});

// ===================== V17 代码练习：进入在线编程工作台 =====================
const startingQuestionId = ref<number | null>(null);

async function startCodePractice(row: ExamQuestionDTO) {
  if (!courseId.value) {
    message.warning('请先选择练习课程');
    return;
  }
  if (startingQuestionId.value === row.id) return;
  startingQuestionId.value = row.id;
  try {
    const record = await examRecordApi.startCodePractice({
      courseId: courseId.value,
      questionId: row.id,
    });
    if (!record?.workspaceId) {
      message.error('练习工作区未就绪，请稍后重试');
      return;
    }
    router.push(
      `/workspace/${record.workspaceId}?recordId=${record.id}&questionId=${row.id}&fullscreen=1`,
    );
  } catch {
    // 拦截器统一处理
  } finally {
    startingQuestionId.value = null;
  }
}

// ===================== 主机选择弹窗（终端练习） =====================
const hostModalVisible = ref(false);
const hosts = ref<HostDTO[]>([]);
const hostLoading = ref(false);
const selectedHostId = ref<number | undefined>(undefined);
const selectedQuestion = ref<ExamQuestionDTO | null>(null);

const hostOptions = computed(() =>
  hosts.value.map((h) => ({
    label: h.name || `${h.username}@${h.ip}:${h.port}`,
    value: h.id,
  })),
);

async function openPractice(record: ExamQuestionDTO) {
  selectedQuestion.value = record;
  selectedHostId.value = undefined;
  hostLoading.value = true;
  hostModalVisible.value = true;
  try {
    hosts.value = (await hostApi.listHosts()) ?? [];
    // 只展示启用的主机
    hosts.value = hosts.value.filter((h) => h.enabled);
  } catch {
    // 拦截器统一处理
  } finally {
    hostLoading.value = false;
  }
}

function confirmPractice() {
  if (!selectedHostId.value) {
    message.warning('请选择练习主机');
    return false;
  }
  const questionId = selectedQuestion.value?.id;
  if (!questionId) {
    return false;
  }
  router.push(`/exercise/${questionId}?hostId=${selectedHostId.value}`);
  return false; // 手动控制关闭
}

// ===================== 辅助函数 =====================
function difficultyLabel(d?: string): string {
  return d === 'EASY' ? '易' : d === 'MEDIUM' ? '中' : '难';
}

function difficultyType(d?: string): 'success' | 'warning' | 'error' {
  return d === 'EASY' ? 'success' : d === 'MEDIUM' ? 'warning' : 'error';
}

function chapterPercent(ch: ExamChapterVO): number {
  if (!ch.totalQuestions || ch.totalQuestions === 0) return 0;
  return Math.round((ch.completedQuestions / ch.totalQuestions) * 100);
}

// ===================== 折叠面板展开项 =====================
const expandedNames = ref<string[]>([]);

function handleExpandedNamesChange(names: string[]) {
  expandedNames.value = names;
}

/** 默认展开第一个解锁的章节 */
function initExpandedNames() {
  const firstUnlocked = chapters.value.find((c) => c.unlocked);
  if (firstUnlocked) {
    expandedNames.value = [String(firstUnlocked.chapterId ?? 'unclassified')];
  }
}

// ===================== 题目列表列 =====================
function buildColumns() {
  return [
    {
      title: '题目名称',
      key: 'name',
      width: 180,
      ellipsis: { tooltip: true },
    },
    {
      title: '题目要求',
      key: 'title',
      ellipsis: true,
      minWidth: 260,
    },
    {
      title: '难度',
      key: 'difficulty',
      width: 90,
      align: 'center' as const,
      render: (row: ExamQuestionDTO) =>
        h(
          NTag,
          { type: difficultyType(row.difficulty), size: 'small' },
          () => difficultyLabel(row.difficulty),
        ),
    },
    { title: '分值', key: 'score', width: 70, align: 'center' as const },
    {
      title: '建议时长(分)',
      key: 'suggestedDuration',
      width: 110,
      align: 'center' as const,
    },
    {
      title: '操作',
      key: 'action',
      width: 190,
      align: 'center' as const,
      fixed: 'right' as const,
      render: (row: ExamQuestionDTO) =>
        h('div', { class: 'flex items-center justify-center gap-1' }, [
          h(
            NTooltip,
            { trigger: 'hover' },
            {
              trigger: () =>
                withDirectives(
                  h(
                    NButton,
                    {
                      type: 'primary',
                      size: 'small',
                      loading: startingQuestionId.value === row.id,
                      onClick: () => startCodePractice(row),
                    },
                    {
                      icon: () => h(NIcon, null, () => h(CodeIcon)),
                      default: () => '练习',
                    },
                  ),
                  [[accessDirective, 'exam:practice']],
                ),
              default: () => '进入在线编辑页面完成该题并提交',
            },
          ),
          h(
            NTooltip,
            { trigger: 'hover' },
            {
              trigger: () =>
                withDirectives(
                  h(
                    NButton,
                    {
                      size: 'small',
                      quaternary: true,
                      onClick: () => openPractice(row),
                    },
                    {
                      icon: () => h(NIcon, null, () => h(TerminalIcon)),
                      default: () => '终端',
                    },
                  ),
                  [[accessDirective, 'exam:practice']],
                ),
              default: () => '选择 SSH 主机在终端中练习',
            },
          ),
        ]),
    },
  ];
}

// 初始化
loadCourses();
loadData().then(() => initExpandedNames());
</script>

<template>
  <div class="p-4">
    <!-- 标题 + 练习课程（代码练习的工作区按 用户+课程 唯一） -->
    <div class="mb-4 flex flex-wrap items-start justify-between gap-3">
      <div>
        <h2 class="text-lg font-medium">上机练习</h2>
        <p class="text-sm text-gray-500">
          按章节渐进式解锁：完成前一章节所有题目后自动解锁下一章节
        </p>
      </div>
      <div class="flex items-center gap-2">
        <span class="text-sm text-gray-500">练习课程</span>
        <n-select
          :value="courseId"
          :options="courseOptions"
          placeholder="请选择课程"
          filterable
          style="width: 260px"
          @update:value="onCourseChange"
        />
      </div>
    </div>

    <!-- 顶部统计 Banner -->
    <div class="mb-4 grid grid-cols-2 gap-3 md:grid-cols-4" :style="statCardVars">
      <div class="stat-card">
        <div class="stat-label">已完成题目</div>
        <div class="stat-value">
          <span class="text-green-500">{{ summary.completedQuestions }}</span>
          <span class="stat-divider">/</span>
          <span>{{ summary.totalQuestions }}</span>
        </div>
      </div>
      <div class="stat-card">
        <div class="stat-label">已完成章节</div>
        <div class="stat-value">
          <span class="text-blue-500">{{ summary.completedChapters }}</span>
          <span class="stat-divider">/</span>
          <span>{{ summary.totalChapters }}</span>
        </div>
      </div>
      <div class="stat-card">
        <div class="stat-label">总体进度</div>
        <div class="stat-value">
          <span class="text-orange-500">{{ summary.percent }}</span>
          <span class="stat-unit">%</span>
        </div>
      </div>
      <div class="stat-card">
        <div class="stat-label">剩余题目</div>
        <div class="stat-value">
          <span class="text-red-500">{{ summary.totalQuestions - summary.completedQuestions }}</span>
          <span class="stat-unit">题</span>
        </div>
      </div>
    </div>

    <n-spin :show="loading">
      <n-collapse
        v-if="chapters.length"
        :expanded-names="expandedNames"
        arrow-placement="right"
        @update:expanded-names="handleExpandedNamesChange"
      >
        <n-collapse-item
          v-for="chapter in chapters"
          :key="String(chapter.chapterId ?? 'unclassified')"
          :name="String(chapter.chapterId ?? 'unclassified')"
          :disabled="!chapter.unlocked"
        >
          <!-- 章节标题：图标 + 名称 + 进度条 + 统计 -->
          <template #header>
            <div class="flex items-center gap-3 w-full">
              <n-icon v-if="!chapter.unlocked" class="text-gray-400 shrink-0">
                <LockIcon />
              </n-icon>
              <n-icon v-else class="text-green-500 shrink-0">
                <CheckCircleIcon />
              </n-icon>
              <span class="font-medium shrink-0">{{ chapter.chapterName }}</span>
              <!-- 章节进度条 -->
              <div v-if="chapter.unlocked" class="chapter-progress">
                <n-progress
                  type="line"
                  :percentage="chapterPercent(chapter)"
                  :show-indicator="false"
                  :height="6"
                  :border-radius="3"
                  :status="
                    chapter.completedQuestions >= chapter.totalQuestions && chapter.totalQuestions > 0
                      ? 'success'
                      : 'default'
                  "
                />
              </div>
            </div>
          </template>

          <!-- 章节统计标签 -->
          <template #header-extra>
            <div class="flex items-center gap-2">
              <n-tag
                v-if="chapter.unlocked"
                :type="
                  chapter.completedQuestions >= chapter.totalQuestions && chapter.totalQuestions > 0
                    ? 'success'
                    : 'warning'
                "
                size="small"
              >
                {{ chapter.completedQuestions }}/{{ chapter.totalQuestions }} 题
              </n-tag>
              <n-tag v-else type="warning" size="small">未解锁</n-tag>
            </div>
          </template>

          <!-- 锁定提示 -->
          <div
            v-if="!chapter.unlocked"
            class="flex items-center justify-center py-8 text-gray-400"
          >
            <n-icon size="20" class="mr-2"><LockIcon /></n-icon>
            <span>完成前一章节的所有题目后即可解锁</span>
          </div>

          <!-- 解锁章节的题目列表 -->
          <n-data-table
            v-else
            :columns="buildColumns()"
            :data="chapter.questions"
            :row-key="(row: ExamQuestionDTO) => row.id"
            :scroll-x="800"
            :pagination="false"
            size="small"
          />
        </n-collapse-item>
      </n-collapse>

      <n-empty v-else description="暂无上线题目" />
    </n-spin>

    <!-- 主机选择弹窗 -->
    <n-modal
      v-model:show="hostModalVisible"
      title="选择练习主机（终端练习）"
      preset="dialog"
      positive-text="确定"
      negative-text="取消"
      :positive-button-props="{ type: 'primary' }"
      :style="{ width: '480px' }"
      :closable="true"
      :mask-closable="false"
      @positive-click="confirmPractice"
      @negative-click="() => (hostModalVisible = false)"
    >
      <n-spin :show="hostLoading">
        <n-form label-placement="top">
          <n-form-item label="练习题目">
            <span class="text-gray-500">
              {{ selectedQuestion?.title?.substring(0, 80)
              }}{{ (selectedQuestion?.title?.length ?? 0) > 80 ? '...' : '' }}
            </span>
          </n-form-item>
          <n-form-item label="选择主机" required>
            <n-select
              v-model:value="selectedHostId"
              :options="hostOptions"
              placeholder="请选择一台启用状态的SSH主机"
              style="width: 100%"
            />
          </n-form-item>
        </n-form>
        <n-empty
          v-if="!hostLoading && !hosts.length"
          description="暂无可用的启用主机"
        />
      </n-spin>
    </n-modal>
  </div>
</template>

<style scoped>
.stat-card {
  padding: 12px 16px;
  border-radius: 8px;
  background: var(--sf-stat-bg, #fff);
  border: 1px solid var(--sf-stat-border, rgba(0, 0, 0, 0.06));
  transition: box-shadow 0.2s;
}
.stat-card:hover {
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.08);
}
.stat-label {
  font-size: 12px;
  color: var(--sf-stat-text3, #999);
  margin-bottom: 6px;
}
.stat-value {
  font-size: 22px;
  font-weight: 600;
  line-height: 1.2;
}
.stat-divider {
  margin: 0 4px;
  color: var(--sf-stat-text3, #ccc);
  font-weight: 400;
}
.stat-unit {
  font-size: 14px;
  color: var(--sf-stat-text3, #999);
  margin-left: 2px;
  font-weight: 400;
}

.chapter-progress {
  width: 120px;
  flex-shrink: 0;
}
</style>
