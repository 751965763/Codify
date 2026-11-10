import { requestClient } from '#/api/request';

/** 章节 DTO */
export interface ChapterDTO {
  id: number;
  name: string;
  description?: string;
  sort?: number;
  status?: number;
  createdBy?: number;
}

export interface ChapterCreateRequest {
  name: string;
  description?: string;
  sort?: number;
  status?: number;
}

export interface ChapterUpdateRequest {
  name?: string;
  description?: string;
  sort?: number;
  status?: number;
}

/** 章节维度进度 VO */
export interface ChapterProgressVO {
  chapterId: number;
  chapterName: string;
  sort?: number;
  totalCards: number;
  doneCards: number;
  percent: number;
  isUnlocked: boolean;
}

/** 全局进度 VO */
export interface GlobalProgressVO {
  totalCards: number;
  doneCards: number;
  percent: number;
  totalChapters: number;
  unlockedChapters: number;
}

/** 进度聚合响应 */
export interface ProgressResponse {
  global: GlobalProgressVO;
  chapters: ChapterProgressVO[];
}

/**
 * 学习章节 API。列表按 sort 升序返回（即解锁/展示顺序）。
 */
export function listChapters() {
  return requestClient.get<ChapterDTO[]>('/chapters');
}

export function createChapter(body: ChapterCreateRequest) {
  return requestClient.post<ChapterDTO>('/chapters', body);
}

export function updateChapter(id: number | string, body: ChapterUpdateRequest) {
  return requestClient.put<ChapterDTO>(`/chapters/${id}`, body);
}

export function deleteChapter(id: number | string) {
  return requestClient.delete(`/chapters/${id}`);
}

/** 学习进度聚合（全局 + 章节维度 + 解锁态）。 */
export function getChapterProgress() {
  return requestClient.get<ProgressResponse>('/chapters/progress');
}

export const chapterApi = {
  createChapter,
  deleteChapter,
  getChapterProgress,
  listChapters,
  updateChapter,
};
