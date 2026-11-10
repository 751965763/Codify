import { requestClient } from '#/api/request';
import type { PageResult } from './user';

/**
 * 权限管理 API（V1.2 改造）。
 *
 * <p>V1.2 变更：permission 支持 MENU 和 BUTTON 两种类型。
 * MENU 类型权限控制菜单可见性，BUTTON 类型权限控制按钮显隐。
 * 权限管理页同时展示两类权限。
 */

/** 权限类型选项 */
export const PERMISSION_TYPE_OPTIONS = [
  { label: '菜单', value: 'MENU' },
  { label: '按钮', value: 'BUTTON' },
];

/** 权限 DTO（V1.2：支持 MENU + BUTTON 类型） */
export interface PermissionDTO {
  id: number;
  code: string;
  name: string;
  /** 权限类型：'MENU' 或 'BUTTON' */
  type?: string;
  /** 所属菜单ID（FK→sys_menu.id） */
  menuId: number;
  /** 冗余菜单名称，便于前端列表展示 */
  menuName?: string;
  /** @deprecated 保留兼容 */
  children?: PermissionDTO[];
  sort?: number;
  status?: number;
  createdAt?: string;
  updatedAt?: string;
}

export interface PermissionCreateRequest {
  code: string;
  name: string;
  /** 权限类型：'MENU' 或 'BUTTON'，默认 'BUTTON' */
  type?: string;
  /** 所属菜单ID（必须指向菜单节点，不能是模块） */
  menuId: number;
  sort?: number;
  status?: number;
}

export interface PermissionUpdateRequest {
  code?: string;
  name?: string;
  menuId?: number;
  sort?: number;
  status?: number;
}

/**
 * 分页查询权限。
 * GET /api/permissions
 */
export function pagePermissions(params: {
  keyword?: string;
  current?: number;
  size?: number;
}) {
  return requestClient.get<PageResult<PermissionDTO>>('/permissions', {
    params,
  });
}

/**
 * 查询全部权限。
 * GET /api/permissions/all
 */
export function listPermissions() {
  return requestClient.get<PermissionDTO[]>('/permissions/all');
}

/**
 * @deprecated V8 不再使用三级权限树。前端权限管理页改用菜单树 + 按菜单查询按钮。
 * 保留兼容后端，返回空列表。
 */
export function permissionTree() {
  return requestClient.get<PermissionDTO[]>('/permissions/tree');
}

/**
 * 按菜单ID查询按钮权限列表（V8 新增）。
 * GET /api/permissions/menu/{menuId}
 */
export function listPermissionsByMenuId(menuId: number) {
  return requestClient.get<PermissionDTO[]>(`/permissions/menu/${menuId}`);
}

export function createPermission(body: PermissionCreateRequest) {
  return requestClient.post<PermissionDTO>('/permissions', body);
}

export function updatePermission(
  id: number | string,
  body: PermissionUpdateRequest,
) {
  return requestClient.put<PermissionDTO>(`/permissions/${id}`, body);
}

export function deletePermission(id: number | string) {
  return requestClient.delete(`/permissions/${id}`);
}

export const permissionApi = {
  createPermission,
  deletePermission,
  listPermissions,
  listPermissionsByMenuId,
  pagePermissions,
  permissionTree,
  updatePermission,
};
