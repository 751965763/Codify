import { requestClient } from '#/api/request';
import type { PageResult } from './user';

/** 角色 DTO */
export interface RoleDTO {
  id: number;
  name: string;
  code: string;
  description?: string;
  status?: number;
  createdAt?: string;
  updatedAt?: string;
  /** 已分配权限 id 列表（回显用） */
  permissionIds?: number[];
}

export interface RoleCreateRequest {
  name: string;
  code: string;
  description?: string;
  status?: number;
}

export interface RoleUpdateRequest {
  name?: string;
  code?: string;
  description?: string;
  status?: number;
}

/** 分配权限请求体：{ permissionIds: [] } */
export interface AssignPermissionRequest {
  permissionIds: number[];
}

/**
 * 角色管理 API。
 */
export function pageRoles(params: {
  keyword?: string;
  current?: number;
  size?: number;
}) {
  return requestClient.get<PageResult<RoleDTO>>('/roles', { params });
}

export function listRoles() {
  return requestClient.get<RoleDTO[]>('/roles/all');
}

export function createRole(body: RoleCreateRequest) {
  return requestClient.post<RoleDTO>('/roles', body);
}

export function updateRole(id: number | string, body: RoleUpdateRequest) {
  return requestClient.put<RoleDTO>(`/roles/${id}`, body);
}

export function deleteRole(id: number | string) {
  return requestClient.delete(`/roles/${id}`);
}

export function assignRolePermissions(
  id: number | string,
  permissionIds: number[],
) {
  return requestClient.post(`/roles/${id}/permissions`, {
    permissionIds,
  } as AssignPermissionRequest);
}

export const roleApi = {
  assignRolePermissions,
  createRole,
  deleteRole,
  listRoles,
  pageRoles,
  updateRole,
};
