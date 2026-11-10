import { describe, it, expect, vi, beforeEach } from 'vitest';

// 在 hoisted 作用域中构造可被 vi.mock 工厂引用的桩 requestClient
const { requestClient } = vi.hoisted(() => ({
  requestClient: {
    get: vi.fn(),
    post: vi.fn(),
    put: vi.fn(),
    delete: vi.fn(),
  },
}));

vi.mock('#/api/request', () => ({ requestClient }));

import { listHosts, getHost, createHost, updateHost, deleteHost } from '../host';

describe('host API', () => {
  beforeEach(() => {
    requestClient.get.mockReset();
    requestClient.post.mockReset();
    requestClient.put.mockReset();
    requestClient.delete.mockReset();
  });

  it('listHosts 调用 GET /hosts', () => {
    listHosts();
    expect(requestClient.get).toHaveBeenCalledWith('/hosts');
  });

  it('getHost 调用 GET /hosts/:id', () => {
    getHost(5);
    expect(requestClient.get).toHaveBeenCalledWith('/hosts/5');
  });

  it('createHost 调用 POST /hosts 且 body 正确', () => {
    const body = {
      name: 'web-01',
      ip: '10.0.0.1',
      port: 22,
      username: 'root',
      authType: 'PASSWORD' as const,
      password: 'secret',
    };
    createHost(body);
    expect(requestClient.post).toHaveBeenCalledWith('/hosts', body);
  });

  it('updateHost 调用 PUT /hosts/:id 且 body 正确', () => {
    const body = { username: 'admin' };
    updateHost(9, body);
    expect(requestClient.put).toHaveBeenCalledWith('/hosts/9', body);
  });

  it('deleteHost 调用 DELETE /hosts/:id', () => {
    deleteHost(3);
    expect(requestClient.delete).toHaveBeenCalledWith('/hosts/3');
  });
});
