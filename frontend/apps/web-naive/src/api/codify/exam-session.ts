import { requestClient } from '#/api/request';

/** 客观题选项（不含正确答案标记，防泄漏） */
export interface ObjectiveOptionDTO {
  key: string;
  text: string;
}

/** 逐题作答 DTO */
export interface ExamAnswerDTO {
  id: number;
  sessionId: number;
  questionRefId: number;
  questionId?: number;
  questionName?: string;
  questionTitle?: string;
  questionType: 'HANDS_ON' | 'OBJECTIVE';
  /** 本题分值（卷面） */
  score?: number;
  objectiveStem?: string;
  objectiveOptions?: ObjectiveOptionDTO[];
  /** 客观题作答 JSON：{selectedKeys:["A"]} */
  answerContent?: string;
  autoScore?: number;
  autoDetail?: string;
  manualScore?: number;
  manualComment?: string;
  finalScore?: number;
  status: 'UNANSWERED' | 'ANSWERED' | 'GRADED';
  recordId?: number;
  answeredHosts?: number[];
}

/** 考试作答主记录 DTO */
export interface ExamSessionDTO {
  id: number;
  examId: number;
  examName?: string;
  examTotalScore?: number;
  userId?: number;
  enterTime?: string;
  /** 作答截止时间（倒计时终点） */
  deadline: string;
  submitTime?: string;
  durationSec?: number;
  status: 'ENTERED' | 'SUBMITTED' | 'AUTO_SUBMITTED';
  totalScore?: number;
  reviewStatus?: 'PENDING' | 'DONE';
  reviewComment?: string;
  answers?: ExamAnswerDTO[];
}

/** 保存作答请求 */
export interface ExamAnswerSaveRequest {
  /** 客观题：选中的选项 key 集合 */
  selectedKeys?: string[];
  /** 上机题：作答凭证 exam_record.id */
  recordId?: number;
  /** 上机题：连接过的主机 ID 集合（留痕） */
  hostIds?: number[];
}

/** 批阅条目 */
export interface ExamReviewAnswerItem {
  answerId: number;
  manualScore?: number;
  manualComment?: string;
}

/** 批阅请求 */
export interface ExamReviewRequest {
  answers: ExamReviewAnswerItem[];
  reviewComment?: string;
}

/**
 * 学生考试作答 API。
 *
 * <p>请求客户端已配置 baseURL=/api、成功码 0、responseReturn:'data'，
 * 因此此处路径相对 /api，返回结果直接为业务 data。
 */
export function saveExamAnswer(
  sessionId: number | string,
  answerId: number | string,
  body: ExamAnswerSaveRequest,
) {
  return requestClient.put(`/exam-sessions/${sessionId}/answers/${answerId}`, body);
}

export function submitExamSession(sessionId: number | string) {
  return requestClient.post<ExamSessionDTO>(`/exam-sessions/${sessionId}/submit`);
}

/** EXA-09 本人成绩 */
export function getMyExamResult(sessionId: number | string) {
  return requestClient.get<ExamSessionDTO>(`/exam-sessions/${sessionId}/result`);
}

/** 教师批阅 */
export function reviewExamSession(sessionId: number | string, body: ExamReviewRequest) {
  return requestClient.post<ExamSessionDTO>(`/exam-sessions/${sessionId}/review`, body);
}

export const examSessionApi = {
  saveExamAnswer,
  submitExamSession,
  getMyExamResult,
  reviewExamSession,
};
