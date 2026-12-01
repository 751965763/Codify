import { beforeEach, describe, expect, it, vi } from 'vitest';

const { requestClient } = vi.hoisted(() => ({
  requestClient: { get: vi.fn(), post: vi.fn(), patch: vi.fn() },
}));

vi.mock('#/api/request', () => ({ requestClient }));

import { assignmentApi } from '../assignment';
import { snapshotApi } from '../snapshot';

describe('version history API', () => {
  beforeEach(() => {
    vi.resetAllMocks();
  });

  it('提交记录保留独立快照 ID', async () => {
    requestClient.get.mockResolvedValue([
      { id: 7, snapshotId: 19, gitCommit: 'abc123' },
    ]);
    const rows = await assignmentApi.listSubmissions(4);
    expect(rows[0]).toMatchObject({ id: 7, snapshotId: 19 });
  });

  it('快照文件列表使用快照 ID 查询', async () => {
    requestClient.get.mockResolvedValue([{ path: 'index.html', size: 12 }]);
    await expect(snapshotApi.listFiles(19)).resolves.toEqual([
      { path: 'index.html', size: 12 },
    ]);
    expect(requestClient.get).toHaveBeenCalledWith('/v1/snapshots/19/file-list');
  });

  it('Gitea 历史提交查询携带学生分支', async () => {
    await assignmentApi.giteaCommits(4, 'a4-u8');
    expect(requestClient.get).toHaveBeenCalledWith('/v1/assignments/4/gitea/commits', {
      params: { branch: 'a4-u8' },
    });
  });

  it('历史文件读取同时携带分支、commit 与路径', async () => {
    await assignmentApi.giteaFile(4, 'a4-u8', 'index.html', 'abc123');
    expect(requestClient.get).toHaveBeenCalledWith('/v1/assignments/4/gitea/file', {
      params: { branch: 'a4-u8', path: 'index.html', commitId: 'abc123' },
    });
  });

  it('整作业导出使用作业 ID 而非提交 ID', () => {
    expect(assignmentApi.assignmentArchiveUrl(4)).toBe('/api/v1/assignments/4/archive');
  });
});
