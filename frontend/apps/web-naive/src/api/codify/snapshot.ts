import { requestClient } from '#/api/request';

/**
 * 快照 API（SRS 12 章 /api/v1/snapshots，Sprint 3 FR-04）。
 */
export namespace SnapshotApi {
  export interface GiteaRepositoryDTO {
    organization: string;
    repository: string;
    webUrl: string;
  }

  export interface SnapshotDTO {
    archiveFailReason: null | string;
    archiveStatus: 'DONE' | 'FAILED' | 'NONE' | 'PENDING';
    createdAt: string;
    fileCount: number;
    gitCommit: string;
    id: number;
    label: null | string;
    sizeBytes: number;
    storageKey: null | string;
    /** AUTO / MANUAL / SUBMIT / GUARD */
    type: 'AUTO' | 'GUARD' | 'MANUAL' | 'SUBMIT';
    workspaceId: number;
  }

  export interface SnapshotFile {
    path: string;
    size: number;
  }

  export interface DiffEntry {
    /** ADD / DELETE / MODIFY */
    changeType: 'ADD' | 'DELETE' | 'MODIFY';
    newPath: null | string;
    oldPath: null | string;
  }

  export interface CreateResult {
    snapshot: SnapshotDTO;
    /** 归档裁剪提示（FR-04-07），空数组表示未裁剪 */
    trimmed: string[];
  }
}

export const snapshotApi = {
  /** 快照时间轴（分页） */
  page(workspaceId: number, page = 1, size = 50) {
    return requestClient.get<{
      records: SnapshotApi.SnapshotDTO[];
      total: number;
    }>('/v1/snapshots', { params: { page, size, workspaceId } });
  },

  /** 手动创建命名快照（FR-04-02） */
  create(workspaceId: number, label: string) {
    return requestClient.post<SnapshotApi.CreateResult>('/v1/snapshots', {
      label,
      workspaceId,
    });
  },

  /** 两个快照之间的文件差异（FR-04-04） */
  diff(fromId: number, targetId: number) {
    return requestClient.get<SnapshotApi.DiffEntry[]>(`/v1/snapshots/${fromId}/diff`, {
      params: { targetId },
    });
  },

  /** 读取快照版本中的文件内容 */
  readFileAt(id: number, path: string) {
    return requestClient.get<{ content: string; path: string }>(
      `/v1/snapshots/${id}/files`,
      { params: { path } },
    );
  },

  /** 一键回滚（FR-04-05，回滚前自动 GUARD 快照） */
  listFiles(id: number) {
    return requestClient.get<SnapshotApi.SnapshotFile[]>(`/v1/snapshots/${id}/file-list`);
  },

  rollback(id: number) {
    return requestClient.post<{
      guardCommit: string;
      guardSnapshotId: number;
      message: string;
    }>(`/v1/snapshots/${id}/rollback`);
  },

  /** 可选 Gitea 版本库地址；未启用时返回 null。 */
  giteaRepository(workspaceId: number) {
    return requestClient.get<SnapshotApi.GiteaRepositoryDTO | null>('/v1/snapshots/gitea-repository', {
      params: { workspaceId },
    });
  },

  /** 下载快照归档包（MANUAL/SUBMIT） */
  archiveUrl(id: number) {
    return `/api/v1/snapshots/${id}/archive`;
  },
};
