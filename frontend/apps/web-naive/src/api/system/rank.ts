import { requestClient } from '#/api/request';

/** 练习排行榜视图对象（V13：分数来自 exam_record 真实得分） */
export interface RankVO {
  userId: number;
  username?: string;
  /** 用户昵称（后端补全；页面优先展示昵称，缺省回退用户名） */
  nickname?: string;
  /** 计入排名的已评分练习记录数（V13：由 exam_record 聚合） */
  sessionCount?: number;
  /** 真实得分总分（教师改分生效） */
  totalScore?: number;
  /** 排名（稠密排名，并列同名次） */
  rank?: number;
}

/** 排名展示名：优先昵称，缺省回退用户名，再回退「用户{id}」 */
export function rankDisplayName(row: RankVO): string {
  return row.nickname || row.username || `用户${row.userId}`;
}

/** 排行榜明细：已评分练习记录（与主榜同源，逐条得分之和 == 主榜总分） */
export interface RankRecord {
  recordId: number;
  questionTitle?: string;
  hostName?: string;
  hostIp?: string;
  startTime?: string;
  durationSec?: number;
  score?: number;
  manualScore?: number;
  /** 展示分 = COALESCE(manualScore, score) */
  displayScore?: number;
  status?: string;
}

/**
 * 练习排行榜 API。
 */
export function rankList() {
  return requestClient.get<RankVO[]>('/rank');
}

export function userSessions(userId: number | string) {
  return requestClient.get<RankRecord[]>(`/rank/${userId}/sessions`);
}

export const rankApi = {
  rankList,
  userSessions,
};
