import { requestClient } from '#/api/request';

/** 难易程度 */
export type Difficulty = 'EASY' | 'MEDIUM' | 'HARD';

/** 可见范围 */
export type VisibleScope = 'PUBLIC' | 'ORGANIZATION' | 'PRIVATE';

/** 题目类型（V11 QBK-02/03） */
export type QuestionType = 'HANDS_ON' | 'OBJECTIVE';

/** 客观题选项 */
export interface ObjectiveOptionInput {
  key: string;
  text: string;
}

/** 客观题内容（QBK-03：选项 + 正确答案） */
export interface ObjectiveContent {
  stem?: string;
  options?: ObjectiveOptionInput[];
  correctKeys?: string[];
  objectiveType?: 'SINGLE' | 'MULTI' | 'JUDGE';
}

/** 上机题目 DTO */
export interface ExamQuestionDTO {
  id: number;
  title: string;
  name?: string;
  referenceAnswer: string;
  /** V11 新增：题目类型 HANDS_ON=上机操作题 / OBJECTIVE=客观题 */
  questionType?: QuestionType;
  /** V11 新增：客观题内容 JSON（含 correctKeys，仅教师端） */
  objectiveContent?: string;
  difficulty: Difficulty;
  score: number;
  suggestedDuration?: number;
  isOnline: boolean;
  /** 可见范围 */
  visibleScope?: VisibleScope;
  /** 可见组织 id 列表（visibleScope=ORGANIZATION 时） */
  orgIds?: number[];
  recommendedGroupId?: number | null;
  /** 所属章节ID */
  chapterId?: number | null;
  /** 所属章节名称 */
  chapterName?: string;
  createdBy?: number;
  createdAt: string;
  updatedAt: string;
}

/** 创建题目请求 */
export interface ExamQuestionCreateRequest {
  title: string;
  name?: string;
  referenceAnswer: string;
  /** V11 新增：题目类型（默认 HANDS_ON） */
  questionType?: QuestionType;
  /** V11 新增：客观题内容 JSON */
  objectiveContent?: string;
  difficulty: string;
  score: number;
  suggestedDuration?: number;
  isOnline?: boolean;
  /** 可见范围 */
  visibleScope?: VisibleScope;
  /** 可见组织 id 列表（visibleScope=ORGANIZATION 时） */
  orgIds?: number[];
  recommendedGroupId?: number | null;
  /** 所属章节ID */
  chapterId?: number | null;
}

/** 更新题目请求 */
export interface ExamQuestionUpdateRequest {
  title?: string;
  name?: string;
  referenceAnswer?: string;
  /** V11 新增：题目类型 */
  questionType?: QuestionType;
  /** V11 新增：客观题内容 JSON */
  objectiveContent?: string;
  difficulty?: string;
  score?: number;
  suggestedDuration?: number;
  isOnline?: boolean;
  /** 可见范围 */
  visibleScope?: VisibleScope;
  /** 可见组织 id 列表（visibleScope=ORGANIZATION 时） */
  orgIds?: number[];
  recommendedGroupId?: number | null;
  /** 所属章节ID（null 表示取消关联） */
  chapterId?: number | null;
}

/** 分页查询参数 */
export interface ExamQuestionPageParams {
  keyword?: string;
  difficulty?: string;
  isOnline?: boolean;
  /** 章节ID过滤 */
  chapterId?: number;
  /** V11 新增：题目类型过滤 */
  questionType?: QuestionType;
  /** 后端分页参数名为 current（@RequestParam(defaultValue = "1") long current） */
  current?: number;
  size?: number;
}

/** 章节分组视图（需求2：章节解锁） */
export interface ExamChapterVO {
  chapterId: number | null;
  chapterName: string;
  sort?: number;
  unlocked: boolean;
  totalQuestions: number;
  completedQuestions: number;
  questions: ExamQuestionDTO[];
}

/**
 * V17 练习页题目视图（登录即可读）。
 *
 * <p>服务端刻意不下发 referenceAnswer 与 objectiveContent（含 correctKeys），
 * 因此编程工作台的「题目内容」抽屉可安全展示给学生。
 */
export interface ExamPracticeQuestionDTO {
  id: number;
  title: string;
  name?: string;
  questionType?: QuestionType;
  difficulty?: Difficulty;
  score?: number;
  suggestedDuration?: number;
  chapterName?: string;
}

/**
 * 上机题目管理 API。
 *
 * <p>请求客户端已配置 baseURL=/api、成功码 0、responseReturn:'data'，
 * 因此此处路径相对 /api，返回结果直接为业务 data。
 */
export function listExamQuestions(params?: ExamQuestionPageParams) {
  return requestClient.get('/exam-questions', { params });
}

export function listOnlineQuestions(params?: ExamQuestionPageParams) {
  return requestClient.get('/exam-questions/online', { params });
}

/** 按章节分组查询已上线题目（含解锁状态，需求2） */
export function listOnlineByChapter() {
  return requestClient.get<ExamChapterVO[]>('/exam-questions/chapters');
}

export function getExamQuestion(id: number | string) {
  return requestClient.get<ExamQuestionDTO>(`/exam-questions/${id}`);
}

/** V17 练习页题目内容（登录即可读，不含参考答案与客观题选项） */
export function getPracticeQuestion(id: number | string) {
  return requestClient.get<ExamPracticeQuestionDTO>(`/exam-questions/${id}/practice`);
}

export function createExamQuestion(body: ExamQuestionCreateRequest) {
  return requestClient.post<ExamQuestionDTO>('/exam-questions', body);
}

export function updateExamQuestion(
  id: number | string,
  body: ExamQuestionUpdateRequest,
) {
  return requestClient.put<ExamQuestionDTO>(`/exam-questions/${id}`, body);
}

export function deleteExamQuestion(id: number | string) {
  return requestClient.delete(`/exam-questions/${id}`);
}

export function onlineExamQuestion(id: number | string) {
  return requestClient.put(`/exam-questions/${id}/online`);
}

export function offlineExamQuestion(id: number | string) {
  return requestClient.put(`/exam-questions/${id}/offline`);
}

export function exportExamQuestions(params?: ExamQuestionPageParams) {
  return requestClient.get('/exam-questions/export', { params });
}

export const examQuestionApi = {
  listExamQuestions,
  listOnlineQuestions,
  listOnlineByChapter,
  getExamQuestion,
  getPracticeQuestion,
  createExamQuestion,
  updateExamQuestion,
  deleteExamQuestion,
  onlineExamQuestion,
  offlineExamQuestion,
  exportExamQuestions,
};
