import { requestClient } from '#/api/request';

/** 用户 DTO（不含密码等敏感字段） */
export interface UserDTO {
  id: number;
  username: string;
  nickname?: string;
  status?: number;
  email?: string;
  phone?: string;
  lastLoginTime?: string;
  loginFailCount?: number;
  createdBy?: number;
  /** 所属组织ID（软关联 organization.id） */
  orgId?: number;
  /** 所属组织名称（服务端回填） */
  orgName?: string;
  createdAt?: string;
  updatedAt?: string;
  /** 已分配角色 id 列表（回显用） */
  roleIds?: number[];
}

/** 创建用户请求 */
export interface UserCreateRequest {
  username: string;
  nickname?: string;
  password: string;
  status?: number;
  email?: string;
  phone?: string;
  /** 所属组织ID（可选） */
  orgId?: number;
}

/** 更新用户请求（部分更新，所有字段均可空） */
export interface UserUpdateRequest {
  username?: string;
  nickname?: string;
  password?: string;
  status?: number;
  email?: string;
  phone?: string;
  /** 所属组织ID（可选） */
  orgId?: number;
}

/** 分配角色请求体：{ roleIds: [] } */
export interface AssignRoleRequest {
  roleIds: number[];
}

/** MyBatis-Plus IPage 分页结构 */
export interface PageResult<T> {
  records: T[];
  total: number;
  size: number;
  current: number;
  pages: number;
}

/** 批量导入单行：用户名 / 昵称 / 所属组织名称 */
export interface UserImportRow {
  username: string;
  nickname?: string;
  orgName?: string;
}

/** 批量导入结果 */
export interface UserImportResult {
  imported: number;
  skipped: number;
  errors: string[];
  defaultPassword: string;
}

/**
 * 用户管理 API。
 *
 * <p>请求客户端已配置 baseURL=/api、成功码 0、responseReturn:'data'，
 * 因此此处路径相对 /api，返回结果直接为业务 data。
 */
export function pageUsers(params: {
  keyword?: string;
  orgId?: number;
  current?: number;
  size?: number;
}) {
  return requestClient.get<PageResult<UserDTO>>('/users', { params });
}

export function listUsers() {
  return requestClient.get<UserDTO[]>('/users/all');
}

export function createUser(body: UserCreateRequest) {
  return requestClient.post<UserDTO>('/users', body);
}

/** 批量导入用户（组织按名称匹配，需已存在） */
export function importUsers(rows: UserImportRow[]) {
  return requestClient.post<UserImportResult>('/users/import', rows);
}

export function updateUser(id: number | string, body: UserUpdateRequest) {
  return requestClient.put<UserDTO>(`/users/${id}`, body);
}

export function deleteUser(id: number | string) {
  return requestClient.delete(`/users/${id}`);
}

export function assignUserRoles(id: number | string, roleIds: number[]) {
  return requestClient.post(`/users/${id}/roles`, { roleIds } as AssignRoleRequest);
}

/**
 * 管理员重置用户密码（newPassword 可空 = 自动生成 8 位临时密码）。
 * 返回临时密码（转告学生）；重置后该用户全部刷新令牌撤销。
 */
export function resetUserPassword(id: number | string, newPassword?: string) {
  return requestClient.put<{ tempPassword: string }>(`/users/${id}/reset-password`, {
    newPassword: newPassword ?? null,
  });
}

export const userApi = {
  assignUserRoles,
  resetUserPassword,
  createUser,
  deleteUser,
  importUsers,
  listUsers,
  pageUsers,
  updateUser,
};
