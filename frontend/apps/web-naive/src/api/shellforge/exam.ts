import { requestClient } from '#/api/request';
import type { ExamSessionDTO } from '#/api/shellforge/exam-session';

/** 考试（试卷）状态 */
export type ExamStatus = 'DRAFT' | 'PUBLISHED' | 'WITHDRAWN';

/** 考试状态机（服务器时间计算，EXA-01） */
export type ExamRunStatus = 'NOT_STARTED' | 'IN_PROGRESS' | 'ENDED';

/** 试卷题目引用 */
export interface ExamQuestionRefDTO {
  id: number;
  examId: number;
  questionId: number;
  sortNo: number;
  score: number;
  snapshot?: string;
  questionName?: string;
  questionTitle?: string;
  questionType?: 'HANDS_ON' | 'OBJECTIVE';
  questionDifficulty?: string;
}

/** 考试（试卷）DTO */
export interface ExamDTO {
  id: number;
  name: string;
  description?: string;
  startTime: string;
  endTime: string;
  durationMin: number;
  status: ExamStatus;
  totalScore: number;
  allowReconnect?: boolean;
  createdByName?: string;
  createdAt?: string;
  updatedAt?: string;
  orgIds?: number[];
  orgNames?: string[];
  hostIds?: number[];
  questionRefs?: ExamQuestionRefDTO[];
}

/** 保存试卷基本信息请求 */
export interface ExamSaveRequest {
  name: string;
  description?: string;
  startTime: string;
  endTime: string;
  durationMin: number;
  allowReconnect?: boolean;
}

/** 组卷条目 */
export interface ExamQuestionRefItemRequest {
  questionId: number;
  sortNo?: number;
  score: number;
}

/** 发布请求 */
export interface ExamPublishRequest {
  orgIds: number[];
  /** 为空 = 不限定主机（学生自选 + 留痕） */
  hostIds?: number[];
}

/** 试卷分页参数 */
export interface ExamPageParams {
  keyword?: string;
  status?: string;
  page?: number;
  size?: number;
}

/** 单题得分（教师成绩列表） */
export interface ExamAnswerScoreVO {
  answerId?: number;
  questionRefId: number;
  questionName?: string;
  questionType?: 'HANDS_ON' | 'OBJECTIVE';
  score?: number;
  autoScore?: number;
  manualScore?: number;
  finalScore?: number;
  /** 客观题作答 JSON（批阅端展示） */
  answerContent?: string;
  /** 上机题自动评分明细 JSON（批阅端展示建议分明细） */
  autoDetail?: string;
  /** V12 新增：作答凭证 ID（exam_record.id，上机题批阅时据此拉取终端会话记录） */
  recordId?: number;
}

/** 学生成绩 VO（EXM-09） */
export interface ExamResultVO {
  sessionId: number;
  userId: number;
  username?: string;
  realName?: string;
  orgName?: string;
  sessionStatus?: 'ENTERED' | 'SUBMITTED' | 'AUTO_SUBMITTED';
  durationSec?: number;
  totalScore?: number;
  reviewStatus?: 'PENDING' | 'DONE';
  answers?: ExamAnswerScoreVO[];
}

/** 我的考试 VO（EXA-01） */
export interface ExamVO {
  id: number;
  name: string;
  description?: string;
  startTime: string;
  endTime: string;
  durationMin: number;
  examStatus: ExamRunStatus;
  totalScore?: number;
  mySessionId?: number;
  mySessionStatus?: 'ENTERED' | 'SUBMITTED' | 'AUTO_SUBMITTED';
  myTotalScore?: number;
  myReviewStatus?: 'PENDING' | 'DONE';
}

/** 主机对外 DTO（与 api/shellforge/host.ts 一致的精简版，避免循环依赖） */
export interface ExamHostDTO {
  id: number;
  name?: string;
  ip: string;
  port: number;
  username: string;
  enabled?: boolean;
}

/**
 * 上机考试（试卷）API。
 *
 * <p>请求客户端已配置 baseURL=/api、成功码 0、responseReturn:'data'，
 * 因此此处路径相对 /api，返回结果直接为业务 data。
 */
export function pageExams(params?: ExamPageParams) {
  return requestClient.get('/exams', { params });
}

export function getExam(id: number | string) {
  return requestClient.get<ExamDTO>(`/exams/${id}`);
}

export function createExam(body: ExamSaveRequest) {
  return requestClient.post<ExamDTO>('/exams', body);
}

export function updateExam(id: number | string, body: ExamSaveRequest) {
  return requestClient.put<ExamDTO>(`/exams/${id}`, body);
}

export function deleteExam(id: number | string) {
  return requestClient.delete(`/exams/${id}`);
}

/** 保存试卷题目（全量覆盖，生成快照并重算总分） */
export function saveExamQuestions(id: number | string, items: ExamQuestionRefItemRequest[]) {
  return requestClient.put<ExamDTO>(`/exams/${id}/questions`, items);
}

export function publishExam(id: number | string, body: ExamPublishRequest) {
  return requestClient.post<ExamDTO>(`/exams/${id}/publish`, body);
}

export function withdrawExam(id: number | string) {
  return requestClient.post<ExamDTO>(`/exams/${id}/withdraw`);
}

/** EXM-09 成绩列表 */
export function getExamResults(id: number | string) {
  return requestClient.get<ExamResultVO[]>(`/exams/${id}/results`);
}

/** EXA-01 我的考试（学生） */
export function listMyExams() {
  return requestClient.get<ExamVO[]>('/exams/my');
}

/** EXA-03 进入考试：创建或恢复 exam_session（deadline 一次定死），返回题目列表 */
export function enterExam(examId: number | string) {
  return requestClient.post<ExamSessionDTO>(`/exams/${examId}/enter`);
}

/** EXA-04 考试可选主机列表 */
export function listExamHosts(examId: number | string) {
  return requestClient.get<ExamHostDTO[]>(`/exams/${examId}/hosts`);
}

export const examApi = {
  pageExams,
  getExam,
  createExam,
  updateExam,
  deleteExam,
  saveExamQuestions,
  publishExam,
  withdrawExam,
  getExamResults,
  listMyExams,
  enterExam,
  listExamHosts,
};
