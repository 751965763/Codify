import { requestClient } from '#/api/request';

/**
 * 工作区 API（SRS 12 章 /api/v1/workspaces，Sprint 2）。
 * 路径由服务端按命名空间解析与校验（AC-09 路径越界防护在服务端兜底）。
 */
export namespace WorkspaceApi {
  export interface WorkspaceDTO {
    courseId: number;
    dirPath: string;
    /** 案例模板入口文件（相对路径），默认打开优先使用 */
    entryPath?: string | null;
    id: number;
    /** 课程级 IDE 模式：MONACO=内置编辑器 / CODE_SERVER=容器化 VS Code */
    ideMode: 'CODE_SERVER' | 'MONACO';
    lastActiveAt: null | string;
    namespace: string;
    previewDomain: string;
    runtimeMode: 'ondemand' | 'static';
    sizeBytes: number;
  }

  /** 容器化 IDE 会话信息（GET /workspaces/{id}/ide 时按需拉起容器） */
  export interface IdeInfo {
    /** MONACO：后端未启用 code-server，前端回退内置编辑器 */
    mode: 'CODE_SERVER' | 'MONACO';
    /** code-server 访问地址（带 HMAC 短期令牌），mode=MONACO 时为 null */
    url: null | string;
    /** 心跳间隔（秒） */
    heartbeatSeconds: number;
  }

  export interface TreeNode {
    children?: TreeNode[];
    /** 目录 or 文件 */
    dir: boolean;
    /** 相对路径，如 index.html 或 css/style.css */
    path: string;
    size: number;
  }

  export interface FileContent {
    content: string;
    path: string;
    /** 服务端最后修改时间（冲突检测用） */
    updatedAt: string;
  }

  export interface PreviewInfo {
    /** iframe 的 src（独立源，FR-02-06） */
    url: string;
    /** sandbox 属性（不含 allow-same-origin） */
    sandbox: string;
  }

  export interface PublishResult {
    /** 发布后的公开访问地址 */
    url: string;
    /** 发布时间 */
    publishedAt: string;
    /** 发布文件数 */
    fileCount: number;
    /** 发布总字节数 */
    sizeBytes: number;
    /** 发布来源：dist=构建产物，root=项目源目录 */
    source: 'dist' | 'root';
  }

  export interface WriteRequest {
    /** 目录路径，如 css */
    dir: boolean;
    /** 是否允许覆盖已存在文件（编辑器自动保存传 true） */
    overwrite: boolean;
    /** 打开或上次保存后的服务端版本；为空表示新建或不校验版本 */
    expectedUpdatedAt?: string;
    /** 相对路径（服务端规范化 + 越界校验） */
    path: string;
    /** 文件内容（目录传空） */
    content?: string;
  }

  export interface WriteResult {
    path: string;
    updatedAt: string;
  }
}

export const workspaceApi = {
  /** 创建或获取当前用户在某课程的工作区（幂等，首次填充课程模板） */
  createWorkspace(courseId: number) {
    return requestClient.post<WorkspaceApi.WorkspaceDTO>('/v1/workspaces', {
      courseId,
    });
  },

  getWorkspace(id: number) {
    return requestClient.get<WorkspaceApi.WorkspaceDTO>(`/v1/workspaces/${id}`);
  },

  /**
   * 把某活动（作业 / 上机题）的模板幂等播种到工作区子目录，
   * 返回带活动模板入口文件的最新工作区信息。
   */
  applyTaskTemplate(
    workspaceId: number,
    ownerType: string,
    ownerId: number,
  ) {
    return requestClient.post<WorkspaceApi.WorkspaceDTO>(
      `/v1/workspaces/${workspaceId}/task-template`,
      { ownerType, ownerId },
    );
  },

  tree(id: number) {
    return requestClient.get<WorkspaceApi.TreeNode>(
      `/v1/workspaces/${id}/tree`,
    );
  },

  readFile(id: number, path: string) {
    return requestClient.get<WorkspaceApi.FileContent>(
      `/v1/workspaces/${id}/files`,
      { params: { path } },
    );
  },

  writeFile(id: number, data: WorkspaceApi.WriteRequest) {
    return requestClient.put<WorkspaceApi.WriteResult>(
      `/v1/workspaces/${id}/files`,
      data,
    );
  },

  deleteFile(id: number, path: string) {
    return requestClient.delete<void>(`/v1/workspaces/${id}/files`, {
      params: { path },
    });
  },

  renameFile(id: number, from: string, to: string) {
    return requestClient.post<void>(`/v1/workspaces/${id}/files/rename`, {
      from,
      to,
    });
  },

  mkdir(id: number, path: string) {
    return requestClient.post<void>(`/v1/workspaces/${id}/files/mkdir`, {
      path,
    });
  },

  /** 上传二进制文件（FR-02-04 拖拽上传） */
  uploadFile(id: number, path: string, file: File) {
    const form = new FormData();
    form.append('path', path);
    form.append('file', file);
    return requestClient.post<void>(`/v1/workspaces/${id}/files/upload`, form, {
      headers: { 'Content-Type': 'multipart/form-data' },
    });
  },

  /** 导入项目压缩包（FR-03-08） */
  importZip(id: number, form: FormData, overwrite = false) {
    // 必须显式覆盖请求客户端默认的 application/json：
    // axios 在 JSON 头下会把 FormData 序列化成 JSON 字符串，后端 @RequestPart 解析失败。
    return requestClient.post<number>(
      `/v1/workspaces/${id}/import?overwrite=${overwrite}`,
      form,
      { headers: { 'Content-Type': 'multipart/form-data' } },
    );
  },

  preview(id: number) {
    return requestClient.get<WorkspaceApi.PreviewInfo>(
      `/v1/workspaces/${id}/preview`,
    );
  },

  /** 发布项目到 nginx 发布目录（优先 dist 构建产物，否则源目录） */
  publish(id: number) {
    return requestClient.post<WorkspaceApi.PublishResult>(
      `/v1/workspaces/${id}/publish`,
    );
  },

  /** 申请（或复用）code-server 容器并返回带短期令牌的访问地址 */
  ide(id: number) {
    // 首次进入需创建/启动容器并等待 code-server 就绪，覆盖默认 10s 超时
    return requestClient.get<WorkspaceApi.IdeInfo>(`/v1/workspaces/${id}/ide`, {
      timeout: 180_000,
    });
  },

  /** IDE 心跳：续期容器闲置回收计时 */
  ideHeartbeat(id: number) {
    return requestClient.post<void>(`/v1/workspaces/${id}/ide/heartbeat`);
  },

  /** 主动释放 IDE 容器（离开工作台时调用，腾出实际并发配额） */
  ideRelease(id: number) {
    return requestClient.post<void>(`/v1/workspaces/${id}/ide/release`);
  },
};
