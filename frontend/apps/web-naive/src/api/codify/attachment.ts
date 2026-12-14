import { baseRequestClient, requestClient } from '#/api/request';

import { useAccessStore } from '@vben/stores';

/**
 * 作业附件 API（V1.3）。
 *
 * 附件先上传成「临时态」，提交作业时把 id 放进 submit 请求体的 attachmentIds 绑定；
 * 绑定后冻结，只可预览与下载。
 */
export namespace AttachmentApi {
  export type PreviewKind =
    | 'DOCX'
    | 'IMAGE'
    | 'MARKDOWN'
    | 'OTHER'
    | 'PDF'
    | 'TEXT';

  export interface Attachment {
    /** 提交单 id；空表示尚未随提交绑定 */
    submissionId: null | number;
    contentType: string;
    createdAt: string;
    extension: string;
    fileName: string;
    id: number;
    previewKind: PreviewKind;
    sizeBytes: number;
  }

  export interface AttachmentCount {
    attachmentCount: number;
    submissionId: number;
  }
}

/** 单份上限 10MB、一次提交最多 3 份，与后端 AttachmentTypes 保持一致。 */
export const ATTACHMENT_MAX_SIZE = 10 * 1024 * 1024;
export const ATTACHMENT_MAX_COUNT = 3;
export const ATTACHMENT_ACCEPT =
  '.docx,.doc,.pdf,.png,.jpg,.jpeg,.gif,.webp,.md,.markdown,.txt,.pptx,.ppt,.xlsx,.xls';

export const attachmentApi = {
  /** 上传到临时态（字段名 file / assignmentId） */
  upload(assignmentId: number, file: File) {
    const form = new FormData();
    form.append('assignmentId', String(assignmentId));
    form.append('file', file);
    return requestClient.post<AttachmentApi.Attachment>(
      '/v1/submissions/attachments',
      form,
      { headers: { 'Content-Type': 'multipart/form-data' } },
    );
  },

  /** 删除本人尚未提交的附件 */
  remove(id: number) {
    return requestClient.delete<void>(`/v1/submissions/attachments/${id}`);
  },

  /** 某个提交的附件列表（本人或任课教师） */
  listBySubmission(submissionId: number) {
    return requestClient.get<AttachmentApi.Attachment[]>(
      `/v1/submissions/${submissionId}/attachments`,
    );
  },

  /** 作业下各提交的附件数量（教师端列表用，一次查询） */
  counts(assignmentId: number) {
    return requestClient.get<AttachmentApi.AttachmentCount[]>(
      `/v1/assignments/${assignmentId}/attachment-counts`,
    );
  },

  /**
   * 取附件二进制。走 baseRequestClient 绕开统一响应解包（响应是文件流不是 JSON），
   * 但需手动带上 Bearer 令牌，避免用无鉴权的直链。
   *
   * 注意：baseRequestClient 未挂响应拦截器，download() 解析出的是完整 AxiosResponse，
   * 真正的 Blob 在 response.data 上，必须取出后再交给调用方。
   */
  async file(id: number): Promise<Blob> {
    const accessStore = useAccessStore();
    const response = await baseRequestClient.download<
      Blob | { data?: Blob }
    >(`/v1/submissions/attachments/${id}/file`, {
      headers: { Authorization: `Bearer ${accessStore.accessToken ?? ''}` },
    });
    const payload = (response as { data?: Blob })?.data ?? (response as Blob);
    if (!(payload instanceof Blob)) {
      throw new TypeError('附件响应不是二进制流');
    }
    return payload;
  },

  /** 下载到本地（文件名用原始名） */
  async download(item: AttachmentApi.Attachment) {
    const blob = await attachmentApi.file(item.id);
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = item.fileName;
    link.rel = 'noopener';
    document.body.append(link);
    link.click();
    link.remove();
    URL.revokeObjectURL(url);
  },
};

/** 人类可读大小 */
export function formatAttachmentSize(bytes: number): string {
  if (!bytes) return '0 B';
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / 1024 / 1024).toFixed(2)} MB`;
}
