import type { UserInfo } from '@vben/types';

import { requestClient } from '#/api/request';

/**
 * 获取用户信息
 */
export async function getUserInfoApi() {
  return requestClient.get<UserInfo>('/user/info');
}

/**
 * 修改当前登录用户密码（个人中心）。
 *
 * 后端校验旧密码正确、新旧密码不同（6-64 位）后以 BCrypt 加密存储。
 */
export function changePasswordApi(params: { newPassword: string; oldPassword: string }) {
  return requestClient.put<void>('/user/password', params);
}
