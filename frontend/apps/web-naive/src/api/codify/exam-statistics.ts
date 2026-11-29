import { requestClient } from '#/api/request';
import type { ExamRecordDTO } from '#/api/codify/exam-record';

/**
 * 上机统计 API。
 *
 * <p>请求客户端已配置 baseURL=/api、成功码 0、responseReturn:'data'，
 * 因此此处路径相对 /api，返回结果直接为业务 data。
 */

/** 统计单项（id：组织/章节为数字，状态为英文状态值） */
export interface StatItem {
  id: number | string;
  name: string;
  count: number;
}

/** 上机统计聚合 VO */
export interface ExamStatisticsVO {
  totalSessions: number;
  byOrg: StatItem[];
  byChapter: StatItem[];
  byStatus: StatItem[];
}

/** 明细下钻维度 */
export type StatDimension = 'org' | 'chapter' | 'status';

/** 明细查询参数（dimension=status 时 id 传英文状态值） */
export interface ExamStatisticsDetailParams {
  dimension: StatDimension;
  id: number | string;
  current?: number;
  size?: number;
}

/** 明细分页结果 */
export interface ExamRecordPage {
  records: ExamRecordDTO[];
  total: number;
  current?: number;
  size?: number;
}

/** 查询上机统计聚合数据 */
export function getExamStatistics() {
  return requestClient.get<ExamStatisticsVO>('/exam-statistics/stats');
}

/** 按维度下钻查询明细会话记录 */
export function getExamStatisticsDetail(params: ExamStatisticsDetailParams) {
  return requestClient.get<ExamRecordPage>('/exam-statistics/detail', { params });
}

export const examStatisticsApi = {
  getExamStatistics,
  getExamStatisticsDetail,
};
