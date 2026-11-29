import { requestClient } from '#/api/request';

/** 评分请求 */
export interface GradeRequest {
  examRecordId: number;
  commands?: string[];
}

/** AI 评分请求（V7 新增） */
export interface AiGradeRequest {
  examRecordId: number;
}

/** 单条命令匹配明细 */
export interface MatchDetailDTO {
  expected: string;
  actual: string;
  match: boolean;
}

/** 评分结果 DTO */
export interface GradeResultDTO {
  recordId: number;
  score: number;
  totalScore: number;
  matched: number;
  total: number;
  rate: number;
  status: string;
  details: MatchDetailDTO[];
}

/** AI 扣分项（V7 新增） */
export interface DeductionDTO {
  reason: string;
  points: number;
}

/** AI 评分结果 DTO（V7 新增） */
export interface AiGradeResultDTO {
  score: number;
  maxScore: number;
  comment: string;
  deductions: DeductionDTO[];
}

/**
 * 自动评分 API。
 *
 * <p>请求客户端已配置 baseURL=/api、成功码 0、responseReturn:'data'，
 * 因此此处路径相对 /api，返回结果直接为业务 data。
 */
export function submitGrade(body: GradeRequest) {
  return requestClient.post<GradeResultDTO>('/exam-grade/submit', body);
}

/** V7 新增：提交 AI 评分 */
export function submitAIGrade(body: AiGradeRequest) {
  return requestClient.post<AiGradeResultDTO>('/exam-grade/ai', body);
}

export const examGradeApi = {
  submitGrade,
  submitAIGrade,
};
