import { requestClient } from '#/api/request';

/** 主机分组 DTO（children 用于树形展示） */
export interface HostGroupDTO {
  id: number;
  /** 创建者用户 ID（多租户） */
  userId?: number | null;
  name: string;
  description?: string;
  /** 父级分组 ID（自关联，可多级；顶层为 null） */
  parentId?: number | null;
  sort?: number;
  status?: number;
  createdAt?: string;
  updatedAt?: string;
  children?: HostGroupDTO[];
}

export interface HostGroupCreateRequest {
  name: string;
  description?: string;
  parentId?: number | null;
  sort?: number;
  status?: number;
}

export interface HostGroupUpdateRequest {
  name?: string;
  description?: string;
  parentId?: number | null;
  sort?: number;
  status?: number;
}

/** 获取全部分组（扁平，前端树形渲染用） */
export function listHostGroups() {
  return requestClient.get<HostGroupDTO[]>('/host-groups');
}

/** 获取分组树（嵌套 children） */
export function hostGroupTree() {
  return requestClient.get<HostGroupDTO[]>('/host-groups/tree');
}

export function createHostGroup(body: HostGroupCreateRequest) {
  return requestClient.post<HostGroupDTO>('/host-groups', body);
}

export function updateHostGroup(
  id: number | string,
  body: HostGroupUpdateRequest,
) {
  return requestClient.put<HostGroupDTO>(`/host-groups/${id}`, body);
}

export function deleteHostGroup(id: number | string) {
  return requestClient.delete(`/host-groups/${id}`);
}

export const hostGroupApi = {
  createHostGroup,
  deleteHostGroup,
  hostGroupTree,
  listHostGroups,
  updateHostGroup,
};
