import { requestClient } from '#/api/request';
import type { PageResult } from './user';

/** 学习卡片 DTO */
export interface LearningCardDTO {
  id: number;
  title: string;
  content?: string;
  difficulty?: string;
  tags?: string;
  bgColor?: string;
  status?: number;
  createdBy?: number;
  createdAt?: string;
  updatedAt?: string;
  /** 所属章节 ID（可空） */
  chapterId?: number;
  /** 所属章节名称 */
  chapterName?: string;
  /** 要求学习时长（秒） */
  requiredDurationSec?: number;
  /** 当前用户学习状态：LEARNING / DONE，未开始为 null */
  learningStatus?: string;
  /** 当前用户累计学习时长（秒） */
  accumulatedDurationSec?: number;
  knowledgePointIds?: number[];
  knowledgePointNames?: string[];
}

export interface LearningCardCreateRequest {
  title: string;
  content: string;
  difficulty: string;
  tags?: string;
  bgColor?: string;
  /** 所属章节 ID（可空） */
  chapterId?: number;
  /** 要求学习时长（秒），>= 15 */
  requiredDurationSec?: number;
  knowledgePointIds?: number[];
}

export interface LearningCardUpdateRequest {
  title?: string;
  content?: string;
  difficulty?: string;
  tags?: string;
  bgColor?: string;
  /** 所属章节 ID（可空；传 undefined 表示不修改） */
  chapterId?: number;
  /** 要求学习时长（秒），>= 15 */
  requiredDurationSec?: number;
  /** 传 null 表示不修改关联；传空数组表示清空 */
  knowledgePointIds?: number[];
}

/**
 * 学习卡片 API。支持按知识点 / 难度 / 标签 / 章节筛选。
 */
export function pageCards(params: {
  knowledgePointId?: number;
  difficulty?: string;
  tag?: string;
  chapterId?: number;
  current?: number;
  size?: number;
}) {
  return requestClient.get<PageResult<LearningCardDTO>>('/cards', { params });
}

export function createCard(body: LearningCardCreateRequest) {
  return requestClient.post<LearningCardDTO>('/cards', body);
}

export function updateCard(id: number | string, body: LearningCardUpdateRequest) {
  return requestClient.put<LearningCardDTO>(`/cards/${id}`, body);
}

export function deleteCard(id: number | string) {
  return requestClient.delete(`/cards/${id}`);
}

export const cardApi = {
  createCard,
  deleteCard,
  pageCards,
  updateCard,
};
