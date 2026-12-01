import { beforeEach, describe, expect, it, vi } from 'vitest';

const { baseRequestClient, requestClient } = vi.hoisted(() => ({
  baseRequestClient: { post: vi.fn() },
  requestClient: { post: vi.fn() },
}));

vi.mock('#/api/request', () => ({ baseRequestClient, requestClient }));

import { refreshTokenApi } from '../auth';

describe('refreshTokenApi', () => {
  beforeEach(() => {
    baseRequestClient.post.mockReset();
  });

  it('returns the access token string from the response envelope', async () => {
    baseRequestClient.post.mockResolvedValue({
      data: { code: 0, data: { accessToken: 'new-access-token' } },
    });

    await expect(refreshTokenApi()).resolves.toBe('new-access-token');
    expect(baseRequestClient.post).toHaveBeenCalledWith('/v1/auth/refresh', {
      withCredentials: true,
    });
  });

  it.each([
    null,
    undefined,
    {},
    { data: null },
    { data: {} },
    { data: { accessToken: null } },
    { data: { accessToken: '' } },
    { data: { accessToken: '   ' } },
    { data: { accessToken: 123 } },
  ])('rejects a missing or invalid access token: %j', async (body) => {
    baseRequestClient.post.mockResolvedValue({ data: body });

    await expect(refreshTokenApi()).rejects.toThrow('刷新响应缺少有效访问令牌');
  });
});
