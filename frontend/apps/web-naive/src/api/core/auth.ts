import { isEmpty } from '@vben/utils';

import { baseRequestClient, requestClient } from '#/api/request';

export namespace AuthApi {
  /** 登录接口参数 */
  export interface LoginParams {
    password?: string;
    username?: string;
  }

  /** 登录接口返回值 */
  export interface LoginResult {
    accessToken: string;
  }

  export interface RefreshTokenResult {
    data: string;
    status: number;
  }
}

/**
 * 登录（/api/v1/auth/login）：返回 30 分钟内存态访问令牌；
 * 刷新令牌以 HttpOnly Cookie 下发，前端不接触。
 */
export async function loginApi(data: AuthApi.LoginParams) {
  return requestClient.post<AuthApi.LoginResult>('/v1/auth/login', data);
}

/**
 * 刷新 accessToken（/api/v1/auth/refresh）：凭 HttpOnly Cookie 完成并轮换，
 * 返回新访问令牌字符串。
 */
export async function refreshTokenApi() {
  const resp = await baseRequestClient.post('/v1/auth/refresh', {
    withCredentials: true,
  });
  const body = resp.data as
    | { code?: number; data?: { accessToken?: unknown } }
    | null
    | undefined;
  const accessToken = body?.data?.accessToken;
  if (typeof accessToken !== 'string' || isEmpty(accessToken.trim())) {
    throw new Error('刷新响应缺少有效访问令牌');
  }
  return accessToken;
}

/**
 * 退出登录（/api/v1/auth/logout）：注销登录态、撤销刷新令牌并清除 Cookie。
 */
export async function logoutApi() {
  return baseRequestClient.post('/v1/auth/logout', {
    withCredentials: true,
  });
}

/**
 * 获取用户权限码
 */
export async function getAccessCodesApi() {
  return requestClient.get<string[]>('/auth/codes');
}
