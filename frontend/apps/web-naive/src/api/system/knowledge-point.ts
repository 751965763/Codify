import { requestClient } from '#/api/request';
import type { PageResult } from './user';

/** 知识点 DTO */
export interface KnowledgePointDTO {
  id: number;
  name: string;
  description?: string;
  category?: string;
  createdAt?: string;
  updatedAt?: string;
}

export interface KnowledgePointCreateRequest {
  name: string;
  description?: string;
  category?: string;
}

/**
 * 知识点管理 API。
 */
export function pageKnowledgePoints(params: {
  keyword?: string;
  current?: number;
  size?: number;
}) {
  return requestClient.get<PageResult<KnowledgePointDTO>>(
    '/knowledge-points',
    { params },
  );
}

export function listKnowledgePoints() {
  return requestClient.get<KnowledgePointDTO[]>('/knowledge-points/all');
}

export function createKnowledgePoint(body: KnowledgePointCreateRequest) {
  return requestClient.post<KnowledgePointDTO>('/knowledge-points', body);
}

export function updateKnowledgePoint(
  id: number | string,
  body: KnowledgePointCreateRequest,
) {
  return requestClient.put<KnowledgePointDTO>(
    `/knowledge-points/${id}`,
    body,
  );
}

export function deleteKnowledgePoint(id: number | string) {
  return requestClient.delete(`/knowledge-points/${id}`);
}

export const knowledgePointApi = {
  createKnowledgePoint,
  deleteKnowledgePoint,
  listKnowledgePoints,
  pageKnowledgePoints,
  updateKnowledgePoint,
};
