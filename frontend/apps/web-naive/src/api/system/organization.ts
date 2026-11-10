import { requestClient } from '#/api/request';
import type { PageResult } from '#/api/system/user';

/** 组织 DTO（含用户数） */
export interface OrganizationDTO {
  id: number;
  name: string;
  code: string;
  description?: string;
  status?: number;
  /** 归属该组织的用户数（软关联） */
  userCount?: number;
  createdAt?: string;
  updatedAt?: string;
}

/** 创建组织请求 */
export interface OrganizationCreateRequest {
  name: string;
  code: string;
  description?: string;
  status?: number;
}

/** 更新组织请求（部分更新，所有字段均可空） */
export interface OrganizationUpdateRequest {
  name?: string;
  code?: string;
  description?: string;
  status?: number;
}

/**
 * 组织管理 API。
 *
 * <p>请求客户端已配置 baseURL=/api、成功码 0、responseReturn:'data'，
 * 因此此处路径相对 /api，返回结果直接为业务 data。
 */
export function pageOrganizations(params: {
  keyword?: string;
  current?: number;
  size?: number;
}) {
  return requestClient.get<PageResult<OrganizationDTO>>('/organizations', { params });
}

/** 全部组织列表（用户表单下拉用） */
export function listOrganizations() {
  return requestClient.get<OrganizationDTO[]>('/organizations/all');
}

export function createOrganization(body: OrganizationCreateRequest) {
  return requestClient.post<OrganizationDTO>('/organizations', body);
}

export function updateOrganization(id: number | string, body: OrganizationUpdateRequest) {
  return requestClient.put<OrganizationDTO>(`/organizations/${id}`, body);
}

export function deleteOrganization(id: number | string) {
  return requestClient.delete(`/organizations/${id}`);
}

export const organizationApi = {
  createOrganization,
  deleteOrganization,
  listOrganizations,
  pageOrganizations,
  updateOrganization,
};
