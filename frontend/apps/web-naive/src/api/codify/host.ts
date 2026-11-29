import { requestClient } from '#/api/request';

/** 认证方式 */
export type AuthType = 'PASSWORD' | 'KEY';

/** 主机对外 DTO（不含任何密钥字段） */
export interface HostDTO {
  id: number;
  name?: string;
  ip: string;
  port: number;
  username: string;
  authType: AuthType;
  enabled: boolean;
  /** 所属主机分组 ID（可空=未分组） */
  groupId?: number | null;
  /** 创建者用户 ID（多租户） */
  userId?: number | null;
  createdAt?: string;
  updatedAt?: string;
}

/** 创建主机请求 */
export interface HostCreateRequest {
  name?: string;
  ip: string;
  port?: number;
  username: string;
  authType: AuthType;
  password?: string;
  privateKey?: string;
  passphrase?: string;
  enabled?: boolean;
  /** 所属主机分组 ID（可空=未分组） */
  groupId?: number | null;
}

/** 更新主机请求（部分更新，字段均可空） */
export interface HostUpdateRequest {
  name?: string;
  ip?: string;
  port?: number;
  username?: string;
  authType?: AuthType;
  password?: string;
  privateKey?: string;
  passphrase?: string;
  enabled?: boolean;
  /** 所属主机分组 ID（可空=未分组） */
  groupId?: number | null;
}

/**
 * 主机管理 API。
 *
 * <p>请求客户端已配置 baseURL=/api、成功码 0、responseReturn:'data'，
 * 因此此处路径相对 /api，返回结果直接为业务 data。
 */
export function listHosts() {
  return requestClient.get<HostDTO[]>('/hosts');
}

export function getHost(id: number | string) {
  return requestClient.get<HostDTO>(`/hosts/${id}`);
}

export function createHost(body: HostCreateRequest) {
  return requestClient.post<HostDTO>('/hosts', body);
}

export function updateHost(id: number | string, body: HostUpdateRequest) {
  return requestClient.put<HostDTO>(`/hosts/${id}`, body);
}

export function deleteHost(id: number | string) {
  return requestClient.delete(`/hosts/${id}`);
}

export const hostApi = {
  listHosts,
  getHost,
  createHost,
  updateHost,
  deleteHost,
};
