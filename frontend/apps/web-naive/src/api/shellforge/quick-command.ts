import { requestClient } from '#/api/request';
import type { PageResult } from '#/api/system/user';

// ===================== 快速命令分组（扁平，无 parent_id） =====================

/** 快速命令分组 DTO */
export interface QuickCommandGroupDTO {
  id: number;
  /** 创建者用户 ID（多租户） */
  userId?: number | null;
  name: string;
  description?: string;
  sort?: number;
  status?: number;
  createdAt?: string;
  updatedAt?: string;
}

export interface QuickCommandGroupCreateRequest {
  name: string;
  description?: string;
  sort?: number;
  status?: number;
}

export interface QuickCommandGroupUpdateRequest {
  name?: string;
  description?: string;
  sort?: number;
  status?: number;
}

// ===================== 快速命令 =====================

/** 快速命令 DTO */
export interface QuickCommandDTO {
  id: number;
  groupId: number;
  name: string;
  content: string;
  sort?: number;
  status?: number;
  createdAt?: string;
  updatedAt?: string;
}

export interface QuickCommandCreateRequest {
  groupId: number;
  name: string;
  content: string;
  sort?: number;
  status?: number;
}

export interface QuickCommandUpdateRequest {
  groupId?: number;
  name?: string;
  content?: string;
  sort?: number;
  status?: number;
}

// ===================== 分组 API =====================

/** 获取全部分组（前端客户端渲染，沿用 host 模式） */
export function listQuickCommandGroups() {
  return requestClient.get<QuickCommandGroupDTO[]>('/quick-command-groups');
}

export function createQuickCommandGroup(body: QuickCommandGroupCreateRequest) {
  return requestClient.post<QuickCommandGroupDTO>('/quick-command-groups', body);
}

export function updateQuickCommandGroup(
  id: number | string,
  body: QuickCommandGroupUpdateRequest,
) {
  return requestClient.put<QuickCommandGroupDTO>(
    `/quick-command-groups/${id}`,
    body,
  );
}

export function deleteQuickCommandGroup(id: number | string) {
  return requestClient.delete(`/quick-command-groups/${id}`);
}

export const quickCommandGroupApi = {
  createQuickCommandGroup,
  deleteQuickCommandGroup,
  listQuickCommandGroups,
  updateQuickCommandGroup,
};

// ===================== 命令 API（服务端 IPage 分页） =====================

/** 按分组 + 关键字分页查询命令 */
export function pageQuickCommands(params: {
  groupId: number;
  keyword?: string;
  current?: number;
  size?: number;
}) {
  return requestClient.get<PageResult<QuickCommandDTO>>('/quick-commands', {
    params,
  });
}

export function createQuickCommand(body: QuickCommandCreateRequest) {
  return requestClient.post<QuickCommandDTO>('/quick-commands', body);
}

export function updateQuickCommand(
  id: number | string,
  body: QuickCommandUpdateRequest,
) {
  return requestClient.put<QuickCommandDTO>(`/quick-commands/${id}`, body);
}

export function deleteQuickCommand(id: number | string) {
  return requestClient.delete(`/quick-commands/${id}`);
}

export const quickCommandApi = {
  createQuickCommand,
  deleteQuickCommand,
  pageQuickCommands,
  updateQuickCommand,
};
