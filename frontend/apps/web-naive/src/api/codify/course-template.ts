import { requestClient } from '#/api/request';

/**
 * 课程案例模板 API（一课一套，仅任课教师与超级管理员可管理）。
 *
 * 后端：CourseTemplateController `/api/v1/course-templates`。
 * requestClient 的 baseURL 已含 `/api`，故此处沿用 `/v1/...` 前缀，与 course.ts 一致。
 * 所有读写均以 courseId 为入口，课程管理权由后端 Service 层校验。
 */
export namespace CourseTemplateApi {
  /** 模板文件元数据（不含内容） */
  export interface CourseTemplateFileDTO {
    /** true 表示二进制资源：编辑器只读，只能下载 */
    binary: boolean;
    id: number;
    path: string;
    sizeBytes: number;
    updatedAt: string;
  }

  /** 课程案例模板详情 */
  export interface CourseTemplateDTO {
    courseId: number;
    /** 入口文件路径（未设置时后端回退 index.html） */
    entryPath: string;
    fileCount: number;
    files: CourseTemplateFileDTO[];
    /** 模板不存在时 id 为 0/undefined */
    id?: number;
    /** 1=启用（首次进入按模板播种）0=停用（回退内置模板） */
    status: number;
    totalBytes: number;
    updatedAt: null | string;
  }

  export interface CourseTemplateUpdateRequest {
    entryPath?: string;
    status?: number;
  }

  /** 文本文件内容；二进制文件时 content 为 null，走下载接口 */
  export interface CourseTemplateFileContentDTO {
    binary: boolean;
    content: null | string;
    fileId: number;
    path: string;
  }
}

export const courseTemplateApi = {
  /** 模板详情（含文件元数据列表）；后端会做任课校验 */
  get(courseId: number) {
    return requestClient.get<CourseTemplateApi.CourseTemplateDTO>(
      `/v1/course-templates/${courseId}`,
    );
  },

  /** 更新入口文件 / 启用状态 */
  update(courseId: number, data: CourseTemplateApi.CourseTemplateUpdateRequest) {
    return requestClient.put<void>(`/v1/course-templates/${courseId}`, data);
  },

  /** 删除整套模板 */
  remove(courseId: number) {
    return requestClient.delete<void>(`/v1/course-templates/${courseId}`);
  },

  /** 多文件上传，multipart 字段名 files */
  uploadFiles(courseId: number, files: File[], overwrite = false) {
    const form = new FormData();
    files.forEach((file) => form.append('files', file));
    return requestClient.post<void>(
      `/v1/course-templates/${courseId}/files?overwrite=${overwrite}`,
      form,
      { headers: { 'Content-Type': 'multipart/form-data' } },
    );
  },

  /** 导入 zip 压缩包，multipart 字段名 file */
  importArchive(courseId: number, file: File, overwrite = false) {
    const form = new FormData();
    form.append('file', file);
    return requestClient.post<void>(
      `/v1/course-templates/${courseId}/archive?overwrite=${overwrite}`,
      form,
      { headers: { 'Content-Type': 'multipart/form-data' } },
    );
  },

  /** 读取文本文件内容（二进制文件 content 为 null） */
  readFile(courseId: number, fileId: number) {
    return requestClient.get<CourseTemplateApi.CourseTemplateFileContentDTO>(
      `/v1/course-templates/${courseId}/files/${fileId}`,
    );
  },

  /** 保存文本文件内容 */
  saveFile(courseId: number, fileId: number, content: string) {
    return requestClient.put<void>(
      `/v1/course-templates/${courseId}/files/${fileId}`,
      { content },
    );
  },

  /** 删除单个文件 */
  deleteFile(courseId: number, fileId: number) {
    return requestClient.delete<void>(
      `/v1/course-templates/${courseId}/files/${fileId}`,
    );
  },

  /**
   * 文件下载地址。
   * 该端点返回二进制流而非 R 包装，需用 fetch + blob 并手动携带 Bearer，
   * 不能走 requestClient（响应拦截器会尝试按 JSON 解析）。
   */
  downloadUrl(courseId: number, fileId: number) {
    return `/api/v1/course-templates/${courseId}/files/${fileId}/download`;
  },
};
