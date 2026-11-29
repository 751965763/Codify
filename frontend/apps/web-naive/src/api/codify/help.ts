import { requestClient } from '#/api/request';

/**
 * 求助与分享 API（SRS 12 章，Sprint 5 FR-06）。
 */
export namespace HelpApi {
  export interface FileEntry {
    maskFlag: 'EXCLUDED' | 'MASKED' | 'OK' | 'TOO_LARGE';
    path: string;
    size: number;
  }

  export interface ErrorItem {
    filePath: null | string;
    level: string;
    lineNo: null | number;
    message: string;
    type: string;
  }

  export interface CollectPreview {
    errors: ErrorItem[];
    excludedCount: number;
    files: FileEntry[];
    lastCommit: string;
    maskedCount: number;
  }

  export interface HelpRequestDTO {
    archiveStatus: string;
    courseId: number;
    /** 课程名称（后端按 course_id 回填） */
    courseName: null | string;
    createdAt: string;
    description: null | string;
    domDigest: null | string;
    errorTags: null | string;
    excludedCount: number;
    id: number;
    maskedCount: number;
    pageCaptureKey: null | string;
    snapshotId: null | number;
    /** 当前有效的分享短码（后端随列表回填，用于同步打开新标签页） */
    shareCode: null | string;
    status: 'CLOSED' | 'LOCATED' | 'PENDING' | 'RESOLVED';
    studentId: number;
    /** 学生姓名（后端按 student_id 回填，昵称优先） */
    studentName: null | string;
    title: string;
    viewport: null | string;
    workspaceId: number;
  }

  export interface ShareFile {
    masked: boolean;
    path: string;
    size: number;
  }

  export interface AccessVO {
    errors?: ErrorItem[];
    description: null | string;
    errorTags: null | string;
    excludedCount: number;
    files: ShareFile[];
    helpRequestId: number;
    maskedCount: number;
    pageCaptureKey: null | string;
    reproduceUrl: string;
    status: string;
    title: string;
    viewerIsTeacher: boolean;
    viewerName: string;
  }

  export interface CommentDTO {
    authorId: number;
    content: string;
    createdAt: string;
    filePath: null | string;
    id: number;
    lineNo: null | number;
    parentId: null | number;
  }

  export interface ShareLinkVO {
    expiresAt: string;
    id: number;
    scope: string;
    shortCode: string;
  }
}

export const helpApi = {
  /** 采集脱敏预览（FR-06-06 二次确认数据源） */
  collect(workspaceId: number) {
    return requestClient.get<HelpApi.CollectPreview>('/v1/help-requests/collect', {
      params: { workspaceId },
    });
  },

  /** 发起求助（FR-06-01/07，AC-05：返回分享短链） */
  create(data: {
    contextJson?: string;
    description?: string;
    domDigest?: string;
    excludedPaths?: string[];
    maskedPaths?: string[];
    pageCaptureDataUrl?: string;
    title: string;
    viewport?: string;
    workspaceId: number;
  }) {
    return requestClient.post<{ shareUrl: string; shareLink: HelpApi.ShareLinkVO; helpRequest: HelpApi.HelpRequestDTO }>(
      '/v1/help-requests',
      data,
    );
  },

  /** 求助单列表（教师=任课范围，学生=本人） */
  list(params?: { courseId?: number; status?: string }) {
    return requestClient.get<HelpApi.HelpRequestDTO[]>('/v1/help-requests', {
      params,
    });
  },

  /** 状态流转（FR-06-15） */
  changeStatus(id: number, status: string) {
    return requestClient.patch<HelpApi.HelpRequestDTO>(
      `/v1/help-requests/${id}/status`,
      { status },
    );
  },

  /** 行内批注（FR-06-13） */
  addComment(
    id: number,
    data: { content: string; filePath?: null | string; lineNo?: null | number; parentId?: null | number },
  ) {
    return requestClient.post<HelpApi.CommentDTO>(
      `/v1/help-requests/${id}/comments`,
      data,
    );
  },

  /** 批注列表 */
  comments(id: number) {
    return requestClient.get<HelpApi.CommentDTO[]>(`/v1/help-requests/${id}/comments`);
  },

  /** 签发分享链接（FR-06-08） */
  createShareLink(
    id: number,
    data: { allowDownload?: boolean; expiresInHours?: number; password?: string; scope?: string },
  ) {
    return requestClient.post<HelpApi.ShareLinkVO>(
      `/v1/help-requests/${id}/share-links`,
      data,
    );
  },

  /** 教师工单打开分享页：取有效短链（无则新建 COURSE_STAFF） */
  shareUrl(id: number) {
    return requestClient.get<HelpApi.ShareLinkVO>(`/v1/help-requests/${id}/share-url`);
  },

  /** 撤销分享链接（FR-06-09） */
  revokeShareLink(linkId: number) {
    return requestClient.delete<void>(`/v1/help-requests/share-links/${linkId}`);
  },

  /** 分享访问（四道闸 + 审计，AC-06） */
  access(shortCode: string, password?: string) {
    return requestClient.post<HelpApi.AccessVO>(
      `/v1/share/${shortCode}/access${password ? `?password=${encodeURIComponent(password)}` : ''}`,
      {},
    );
  },

  /** 分享归档文件内容（错误堆栈跳转/代码查看） */
  shareFile(shortCode: string, path: string) {
    return requestClient.get<{ content: string; path: string }>(
      `/v1/share/${shortCode}/files`,
      { params: { path } },
    );
  },

  /** 分享页批注列表 */
  shareComments(shortCode: string) {
    return requestClient.get<HelpApi.CommentDTO[]>(`/v1/share/${shortCode}/comments`);
  },
};
