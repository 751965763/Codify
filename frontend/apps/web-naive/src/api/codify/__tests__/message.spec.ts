import { beforeEach, describe, expect, it, vi } from 'vitest';

const { requestClient } = vi.hoisted(() => ({
  requestClient: {
    get: vi.fn(),
    patch: vi.fn(),
    post: vi.fn(),
  },
}));

vi.mock('#/api/request', () => ({ requestClient }));

import { MessageApi } from '../message';

describe('message API', () => {
  beforeEach(() => {
    vi.resetAllMocks();
  });

  it('分页请求携带未读条件', async () => {
    requestClient.get.mockResolvedValue({ records: [], total: 0 });
    await MessageApi.list({ current: 2, size: 10, unreadOnly: true });
    expect(requestClient.get).toHaveBeenCalledWith('/v1/messages', {
      params: { current: 2, size: 10, unreadOnly: true },
    });
  });

  it('未读数量从响应中提取', async () => {
    requestClient.get.mockResolvedValue({ count: 7 });
    await expect(MessageApi.unreadCount()).resolves.toBe(7);
    expect(requestClient.get).toHaveBeenCalledWith('/v1/messages/unread-count');
  });

  it('单条已读只修改当前消息', async () => {
    await MessageApi.markRead(9);
    expect(requestClient.patch).toHaveBeenCalledWith('/v1/messages/9/read');
  });

  it('全部已读返回更新条数', async () => {
    requestClient.post.mockResolvedValue({ updated: 3 });
    await expect(MessageApi.markAllRead()).resolves.toBe(3);
    expect(requestClient.post).toHaveBeenCalledWith('/v1/messages/read-all');
  });
});
