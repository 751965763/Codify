import { describe, expect, it, vi } from 'vitest';

import { authenticateResponseInterceptor } from './preset-interceptors';

describe('authenticateResponseInterceptor', () => {
  it('does not refresh an unauthenticated login failure', async () => {
    const error = {
      config: { headers: {}, url: '/v1/auth/login' },
      response: { status: 401 },
    };
    const doReAuthenticate = vi.fn();
    const doRefreshToken = vi.fn();
    const client = {
      isRefreshing: false,
      refreshTokenQueue: [],
      request: vi.fn(),
    } as any;
    const interceptor = authenticateResponseInterceptor({
      client,
      doReAuthenticate,
      doRefreshToken,
      enableRefreshToken: true,
      formatToken: (token) => `Bearer ${token}`,
    });

    await expect(interceptor.rejected?.(error)).rejects.toBe(error);
    expect(doRefreshToken).not.toHaveBeenCalled();
    expect(doReAuthenticate).not.toHaveBeenCalled();
  });

  it('refreshes an authenticated request after a 401', async () => {
    const error = {
      config: { headers: { Authorization: 'Bearer expired' }, url: '/v1/users' },
      response: { status: 401 },
    };
    const response = { data: { users: [] } };
    const client = {
      isRefreshing: false,
      refreshTokenQueue: [],
      request: vi.fn().mockResolvedValue(response),
    } as any;
    const interceptor = authenticateResponseInterceptor({
      client,
      doReAuthenticate: vi.fn(),
      doRefreshToken: vi.fn().mockResolvedValue('new-token'),
      enableRefreshToken: true,
      formatToken: (token) => `Bearer ${token}`,
    });

    await expect(interceptor.rejected?.(error)).resolves.toBe(response);
    expect(client.request).toHaveBeenCalledWith('/v1/users', error.config);
  });
});
