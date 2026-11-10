import { requestClient } from '#/api/request';

/** 学习记录 DTO */
export interface LearningRecordDTO {
  id: number;
  cardId: number;
  chapterId?: number;
  status?: string;
  accumulatedDurationSec?: number;
  requiredDurationSec?: number;
  startedAt?: string;
  completedAt?: string;
}

/**
 * 学习计时 API（开始/续学、心跳累加、标记完成）。
 *
 * <p>端点要求登录（@SaCheckLogin）；心跳单跳由后端校验（<=10s 防作弊），前端固定发 5s。
 */
export function startLearning(body: { cardId: number }) {
  return requestClient.post<LearningRecordDTO>('/learning/start', body);
}

export function heartbeatLearning(body: {
  recordId: number;
  deltaSec: number;
  /** 内容是否超出容器、需要滚动才能读完 */
  scrollRequired?: boolean;
  /** 是否已滚动到内容底部 */
  readToBottom?: boolean;
}) {
  return requestClient.post<LearningRecordDTO>('/learning/heartbeat', body);
}

export function completeLearning(body: {
  recordId: number;
  /** 内容是否超出容器、需要滚动才能读完 */
  scrollRequired?: boolean;
  /** 是否已滚动到内容底部 */
  readToBottom?: boolean;
}) {
  return requestClient.post<LearningRecordDTO>('/learning/complete', body);
}

export const learningApi = {
  completeLearning,
  heartbeatLearning,
  startLearning,
};
