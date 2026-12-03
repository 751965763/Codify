import { requestClient } from '#/api/request';

/**
 * 作业 / 练习代码模板 API（一套一活动，任课教师与超级管理员可管理）。
 *
 * 后端：TaskTemplateController `/api/v1/task-templates`。
 * requestClient 的 baseURL 已含 `/api`，故此处沿用 `/v1/...` 前缀，与 course-template.ts 一致。
 * 所有读写均以 `(ownerType, ownerId)` 为入口，管理权由后端 Service 层校验。
 */
export namespace TaskTemplateApi {
  /** owner 类型：ASSIGNMENT=作业 / QUESTION=上机题 */
  export type OwnerType = 'ASSIGNMENT' | 'QUESTION';

  /** 模板文件元数据（不含内容） */
  export interface TaskTemplateFileDTO {
    /** true 表示二进制资源：编辑器只读，只能下载 */
    binary: boolean;
    id: number;
    path: string;
    sizeBytes: number;
    updatedAt: string;
  }

  /** 教师选题目时的下拉项（不含参考答案） */
  export interface QuestionOptionDTO {
    id: number;
    name: null | string;
    title: string;
  }

  /** 活动模板详情；字段与 CourseTemplateDTO 同名，仅入口键不同 */
  export interface TaskTemplateDTO {
    /** false 表示尚未配置模板，前端应禁用编辑/上传 */
    configured: boolean;
    entryPath: string;
    fileCount: number;
    files: TaskTemplateFileDTO[];
    /** 模板不存在时 id 为 0/undefined */
    id?: number;
    ownerId: number;
    ownerType: OwnerType;
    /** 1=启用 0=停用 */
    status: number;
    totalBytes: number;
    updatedAt: null | string;
  }

  export interface TaskTemplateUpdateRequest {
    entryPath?: string;
    status?: number;
  }

  /** 文本文件内容；二进制文件时 content 为 null，走下载接口 */
  export interface TaskTemplateFileContentDTO {
    binary: boolean;
    content: null | string;
    fileId: number;
    path: string;
  }

  /** 课程下有启用模板的活动（学生侧「课程活动模板」下拉数据源） */
  export interface TaskTemplateAvailableDTO {
    entryPath: string;
    label: string;
    ownerId: number;
    ownerType: OwnerType;
  }
}

export const taskTemplateApi = {
  /** 模板详情（含文件元数据列表）；后端会做管理权校验 */
  get(ownerType: TaskTemplateApi.OwnerType, ownerId: number) {
    return requestClient.get<TaskTemplateApi.TaskTemplateDTO>(
      `/v1/task-templates/${ownerType}/${ownerId}`,
    );
  },

  /** 更新入口文件 / 启用状态 */
  update(
    ownerType: TaskTemplateApi.OwnerType,
    ownerId: number,
    data: TaskTemplateApi.TaskTemplateUpdateRequest,
  ) {
    return requestClient.put<void>(
      `/v1/task-templates/${ownerType}/${ownerId}`,
      data,
    );
  },

  /** 删除整套模板 */
  remove(ownerType: TaskTemplateApi.OwnerType, ownerId: number) {
    return requestClient.delete<void>(
      `/v1/task-templates/${ownerType}/${ownerId}`,
    );
  },

  /**
   * 多文件上传，multipart 字段名 files。
   * RequestClient 默认是 application/json，必须显式覆盖 header，否则后端解析失败。
   */
  uploadFiles(
    ownerType: TaskTemplateApi.OwnerType,
    ownerId: number,
    files: File[],
    overwrite = false,
  ) {
    const form = new FormData();
    files.forEach((file) => form.append('files', file));
    return requestClient.post<void>(
      `/v1/task-templates/${ownerType}/${ownerId}/files?overwrite=${overwrite}`,
      form,
      { headers: { 'Content-Type': 'multipart/form-data' } },
    );
  },

  /** 导入 zip 压缩包，multipart 字段名 file */
  importArchive(
    ownerType: TaskTemplateApi.OwnerType,
    ownerId: number,
    file: File,
    overwrite = false,
  ) {
    const form = new FormData();
    form.append('file', file);
    return requestClient.post<void>(
      `/v1/task-templates/${ownerType}/${ownerId}/archive?overwrite=${overwrite}`,
      form,
      { headers: { 'Content-Type': 'multipart/form-data' } },
    );
  },

  /** 读取文本文件内容（二进制文件 content 为 null） */
  readFile(ownerType: TaskTemplateApi.OwnerType, ownerId: number, fileId: number) {
    return requestClient.get<TaskTemplateApi.TaskTemplateFileContentDTO>(
      `/v1/task-templates/${ownerType}/${ownerId}/files/${fileId}`,
    );
  },

  /** 保存文本文件内容 */
  saveFile(
    ownerType: TaskTemplateApi.OwnerType,
    ownerId: number,
    fileId: number,
    content: string,
  ) {
    return requestClient.put<void>(
      `/v1/task-templates/${ownerType}/${ownerId}/files/${fileId}`,
      { content },
    );
  },

  /** 删除单个文件 */
  deleteFile(
    ownerType: TaskTemplateApi.OwnerType,
    ownerId: number,
    fileId: number,
  ) {
    return requestClient.delete<void>(
      `/v1/task-templates/${ownerType}/${ownerId}/files/${fileId}`,
    );
  },

  /**
   * 文件下载地址。
   * 该端点返回二进制流而非 R 包装，需用 fetch + blob 并手动携带 Bearer，
   * 不能走 requestClient（响应拦截器会尝试按 JSON 解析）。
   */
  downloadUrl(
    ownerType: TaskTemplateApi.OwnerType,
    ownerId: number,
    fileId: number,
  ) {
    return `/api/v1/task-templates/${ownerType}/${ownerId}/files/${fileId}/download`;
  },

  /** 课程下有启用模板的作业 / 练习列表 */
  available(courseId: number) {
    return requestClient.get<TaskTemplateApi.TaskTemplateAvailableDTO[]>(
      '/v1/task-templates/available',
      { params: { courseId } },
    );
  },

  /**
   * 教师选题目时的下拉选项（用课程模板权限保护，绕过教师缺失的 exam:question:list）。
   */
  questionOptions() {
    return requestClient.get<TaskTemplateApi.QuestionOptionDTO[]>(
      '/v1/task-templates/question-options',
    );
  },
};
