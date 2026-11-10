import { requestClient } from '#/api/request';

/** 练习记录状态 */
export type ExamRecordStatus =
  | 'IN_PROGRESS'
  | 'SUBMITTED'
  | 'GRADED'
  | 'ABANDONED';

/** 上机练习记录 DTO */
export interface ExamRecordDTO {
  id: number;
  questionId: number;
  questionTitle?: string;
  questionName?: string;
  userId: number;
  username?: string;
  hostId: number;
  hostName?: string;
  hostIp?: string;
  practiceSessionId?: number;
  startTime: string;
  endTime?: string;
  /** V14 完成练习时间（未完成为 undefined） */
  finishTime?: string;
  durationSec?: number;
  score?: number;
  /** V11 新增：教师改分后的最终得分（NULL=未人工干预） */
  manualScore?: number;
  /** V11 新增：最近一次改分批注 */
  adjustComment?: string;
  /** V11 新增：考试作答行ID（非考试练习为 NULL） */
  examAnswerId?: number;
  /** V11 新增：展示分 = COALESCE(manual_score, score) */
  displayScore?: number;
  totalScore?: number;
  /** V11 新增：用户昵称（真实姓名） */
  userRealName?: string;
  /** V11 新增：所属组织名称 */
  orgName?: string;
  scoreDetail?: string;
  /** V7 新增：AI 评分得分 */
  aiScore?: number;
  /** V7 新增：AI 评分明细 JSON */
  aiScoreDetail?: string;
  /** V16 新增：暂存的练习截图地址（逗号分隔，未暂存为 undefined） */
  submitScreenshot?: string;
  /** V16 新增：暂存的命令行输出（未暂存为 undefined） */
  submitOutput?: string;
  status: ExamRecordStatus;
  createdAt: string;
  updatedAt: string;
}

/** 练习记录分页查询参数 */
export interface ExamRecordPageParams {
  page?: number;
  size?: number;
  questionId?: number;
  status?: string;
  userId?: number;
}

/** V11 教师多维查询参数（EXR-01/02） */
export interface ExamRecordSearchParams {
  page?: number;
  size?: number;
  questionId?: number;
  orgId?: number;
  userKeyword?: string;
}

/** V11 改分请求（EXR-04） */
export interface ScoreAdjustRequest {
  newScore: number;
  comment?: string;
}

/** V14 完成练习请求：截图与命令行结果两类凭证至少提交一类（服务端校验） */
export interface FinishPracticeRequest {
  screenshots?: string[];
  commandOutput?: string;
}

/** V11 改分留痕 DTO（EXR-05） */
export interface ScoreAdjustLogDTO {
  id: number;
  targetType: 'EXAM_RECORD' | 'EXAM_ANSWER';
  targetId: number;
  oldScore?: number;
  newScore?: number;
  comment?: string;
  operatorId?: number;
  operatorName?: string;
  createdAt: string;
}

/**
 * 上机练习记录 API。
 *
 * <p>请求客户端已配置 baseURL=/api、成功码 0、responseReturn:'data'，
 * 因此此处路径相对 /api，返回结果直接为业务 data。
 */
export function pageExamRecords(params?: ExamRecordPageParams) {
  return requestClient.get('/exam-records', { params });
}

export function getExamRecord(id: number | string) {
  return requestClient.get<ExamRecordDTO>(`/exam-records/${id}`);
}

// ==================== V11 新增：教师端查询增强 + 改分 / 重跑 ====================

/** EXR-01/02 教师多维查询（题目/组织/学生关键字） */
export function searchExamRecords(params?: ExamRecordSearchParams) {
  return requestClient.get('/exam-records/search', { params });
}

/** EXR-03 记录详情增强 */
export function getExamRecordDetail(id: number | string) {
  return requestClient.get<ExamRecordDTO>(`/exam-records/${id}/detail`);
}

/** EXR-04 教师手动改分（P0） */
export function adjustExamRecordScore(id: number | string, body: ScoreAdjustRequest) {
  return requestClient.post<ExamRecordDTO>(`/exam-records/${id}/adjust-score`, body);
}

/** EXR-05 改分留痕（修改历史） */
export function listExamRecordAdjustLogs(id: number | string) {
  return requestClient.get<ScoreAdjustLogDTO[]>(`/exam-records/${id}/adjust-logs`);
}

/** EXR-07 重跑自动评分（P1，建议分写 ai_score 不覆盖教师分） */
export function regradeExamRecord(id: number | string) {
  return requestClient.post<GradeResultSimpleDTO>(`/exam-records/${id}/regrade`);
}

/** V12 保存终端会话记录（学生交卷前上报：命令+输出快照） */
export function saveExamRecordTranscript(id: number | string, transcript: string) {
  return requestClient.put(`/exam-records/${id}/transcript`, { transcript });
}

/** V12 读取终端会话记录（教师批阅），返回 { transcript } */
export function getExamRecordTranscript(id: number | string) {
  return requestClient.get<{ transcript: string }>(`/exam-records/${id}/transcript`);
}

/** V14 完成练习：提交截图/命令行结果凭证并结束记录（学生端，仅需登录） */
export function finishPractice(id: number | string, body: FinishPracticeRequest) {
  return requestClient.post<ExamRecordDTO>(`/exam-records/${id}/finish`, body);
}

/** V16 暂存练习：仅保存凭证不结束记录（学生端，仅需登录） */
export function draftPractice(id: number | string, body: FinishPracticeRequest) {
  return requestClient.post<ExamRecordDTO>(`/exam-records/${id}/draft`, body);
}

/** 重跑评分结果（精简版，避免与 exam-grade.ts 循环依赖） */
export interface GradeResultSimpleDTO {
  recordId: number;
  score: number;
  totalScore: number;
  matched: number;
  total: number;
  rate: number;
  status: string;
}

export const examRecordApi = {
  pageExamRecords,
  getExamRecord,
  searchExamRecords,
  getExamRecordDetail,
  adjustExamRecordScore,
  listExamRecordAdjustLogs,
  regradeExamRecord,
  saveExamRecordTranscript,
  getExamRecordTranscript,
  finishPractice,
  draftPractice,
};
