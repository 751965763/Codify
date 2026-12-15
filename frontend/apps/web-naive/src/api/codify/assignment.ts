import { requestClient } from '#/api/request';

/**
 * 作业与提交 API（SRS 12 章，Sprint 4 FR-05）。
 */
export namespace AssignmentApi {
  export interface AssignmentDTO {
    allowLate: number;
    cdnAllowlist: null | string;
    createdAt: string;
    deadline: null | string;
    description: null | string;
    engineeringMode: number;
    id: number;
    maxAttempts: number;
    status: number;
    templatePath: null | string;
    title: string;
  }

  /** 列表项附当前用户提交次数 */
  export interface AssignmentWithCount extends AssignmentDTO {
    attemptCount: number;
    /** 是否按小组发布（学生端「小组作业」标识，G2） */
    groupAssignment?: boolean;
    /** 学生命中的小组名（未命中小组范围时为 null） */
    groupName?: null | string;
    /** 发布范围摘要：全部课程 / 2 个班级、1 个小组…（G2） */
    scopeLabel?: null | string;
  }

  /** 作业发布范围条目（G2） */
  export interface AssignmentTargetDTO {
    targetId: number;
    targetName: null | string;
    targetType: 'CLASS' | 'GROUP' | 'STUDENT';
  }

  /** 发布范围写入请求；三类全空即全课程可见 */
  export interface AssignmentTargetRequest {
    classIds?: number[];
    groupIds?: number[];
    studentIds?: number[];
  }

  export interface SubmissionRow {
    assignmentId: number;
    attemptNo: number;
    comment: null | string;
    fileCount: number;
    gitCommit: string;
    gradedAt: null | string;
    id: number;
    lateReason: null | string;
    nickname: null | string;
    score: null | number;
    sizeBytes: number;
    snapshotId: number;
    status: 'LATE' | 'SUBMITTED';
    studentId: number;
    submittedAt: string;
    syncStatus: 'FAILED' | 'PENDING' | 'SYNCED';
    syncFailReason: null | string;
    syncedAt: null | string;
    username: string;
  }

  export interface SubmitResult {
    attemptNo: number;
    gitCommit: string;
    message: string;
    snapshotId: number;
    status: 'LATE' | 'SUBMITTED';
    submissionId: number;
    syncStatus: 'FAILED' | 'PENDING' | 'SYNCED';
  }

  export interface GiteaBranch {
    studentId: number;
    /** 学生展示名（昵称优先，缺失时回退用户名或 ID） */
    studentName?: string;
    giteaUsername: string;
    name: string;
    commitId: string;
    commitMessage: string;
    committedAt: string;
    webUrl: string;
  }

  export interface GiteaBranches {
    enabled: boolean;
    repositoryUrl: string;
    branches: GiteaBranch[];
  }

  export interface GiteaTreeFile {
    path: string;
    sha: string;
    size: number;
  }

  export interface GiteaCommit {
    commitId: string;
    message: string;
    committedAt: string;
    webUrl: string;
  }

  export interface GiteaCommits {
    branch: string;
    webUrl: string;
    commits: GiteaCommit[];
  }

  export interface GiteaTree {
    branch: string;
    commitId: string;
    files: GiteaTreeFile[];
  }

  export interface GiteaFile {
    branch: string;
    commitId: string;
    path: string;
    sha: string;
    size: number;
    binary: boolean;
    content: null | string;
  }
}

export const assignmentApi = {
  /** 课程下作业列表（附带提交次数与发布范围；后端为嵌套结构，此处扁平化） */
  async listByCourse(courseId: number) {
    const rows = await requestClient.get<
      {
        assignment: AssignmentApi.AssignmentDTO;
        attemptCount: number;
        groupAssignment?: boolean;
        groupName?: null | string;
        scopeLabel?: null | string;
      }[]
    >('/v1/assignments', { params: { courseId } });
    return (rows ?? []).map((row) => ({
      ...row.assignment,
      attemptCount: row.attemptCount,
      groupAssignment: row.groupAssignment ?? false,
      groupName: row.groupName ?? null,
      scopeLabel: row.scopeLabel ?? null,
    })) as AssignmentApi.AssignmentWithCount[];
  },

  /** 作业发布范围（G2）：空列表表示全课程可见 */
  listTargets(assignmentId: number) {
    return requestClient.get<AssignmentApi.AssignmentTargetDTO[]>(
      `/v1/assignments/${assignmentId}/targets`,
    );
  },

  /** 覆盖式写入发布范围（G2） */
  saveTargets(
    assignmentId: number,
    data: AssignmentApi.AssignmentTargetRequest,
  ) {
    return requestClient.put<AssignmentApi.AssignmentTargetDTO[]>(
      `/v1/assignments/${assignmentId}/targets`,
      data,
    );
  },

  /** 教师创建作业（FR-05-01） */
  create(data: Partial<AssignmentApi.AssignmentDTO> & { courseId: number }) {
    return requestClient.post<AssignmentApi.AssignmentDTO>('/v1/assignments', data);
  },

  /** 教师更新作业 */
  update(id: number, data: Partial<AssignmentApi.AssignmentDTO>) {
    return requestClient.put<AssignmentApi.AssignmentDTO>(`/v1/assignments/${id}`, data);
  },

  /** 教师删除作业（已有提交时后端拒绝，改归档） */
  remove(id: number) {
    return requestClient.delete<void>(`/v1/assignments/${id}`);
  },

  /** 全班提交列表（教师，FR-05-05） */
  listSubmissions(assignmentId: number) {
    return requestClient.get<AssignmentApi.SubmissionRow[]>(
      `/v1/assignments/${assignmentId}/submissions`,
    );
  },

  /** 当前学生某作业的提交记录（含同步状态） */
  listMySubmissions(assignmentId: number) {
    return requestClient.get<AssignmentApi.SubmissionRow[]>(
      `/v1/assignments/${assignmentId}/my-submissions`,
    );
  },

  /** 失败后按原提交版本重试同步 */
  retrySync(id: number) {
    return requestClient.post<AssignmentApi.SubmissionRow>(
      `/v1/submissions/${id}/sync-retry`,
    );
  },

  /** 当前作业在学生 Gitea 分支上的最新代码 */
  listGiteaBranches(assignmentId: number) {
    return requestClient.get<AssignmentApi.GiteaBranches>(
      `/v1/assignments/${assignmentId}/gitea/branches`,
    );
  },

  assignmentArchiveUrl(assignmentId: number) {
    return `/api/v1/assignments/${assignmentId}/archive`;
  },

  giteaCommits(assignmentId: number, branch: string) {
    return requestClient.get<AssignmentApi.GiteaCommits>(
      `/v1/assignments/${assignmentId}/gitea/commits`,
      { params: { branch } },
    );
  },

  giteaTree(assignmentId: number, branch: string, commitId = '') {
    return requestClient.get<AssignmentApi.GiteaTree>(
      `/v1/assignments/${assignmentId}/gitea/tree`,
      { params: { branch, commitId } },
    );
  },

  giteaFile(assignmentId: number, branch: string, path: string, commitId = '') {
    return requestClient.get<AssignmentApi.GiteaFile>(
      `/v1/assignments/${assignmentId}/gitea/file`,
      { params: { branch, path, commitId } },
    );
  },

  /** 学生提交作业（FR-05-02：返回 commit 号与提交序号；V1.3：可附带已上传的附件） */
  submit(assignmentId: number, lateReason?: string, attachmentIds?: number[]) {
    return requestClient.post<AssignmentApi.SubmitResult>('/v1/submissions', {
      assignmentId,
      lateReason,
      attachmentIds: attachmentIds?.length ? attachmentIds : undefined,
    });
  },

  /** 登记成绩与评语（FR-05-05） */
  grade(id: number, data: { comment?: null | string; score?: null | number }) {
    return requestClient.put<AssignmentApi.SubmissionRow>(
      `/v1/submissions/${id}/grade`,
      data,
    );
  },

  /** 提交版本只读页面复现地址（AC-04，独立源 + 签名令牌） */
  previewUrl(id: number) {
    return requestClient.get<{ sandbox: string; url: string }>(
      `/v1/submissions/${id}/preview`,
    );
  },

  /** 提交归档下载地址 */
  archiveUrl(id: number) {
    return `/api/v1/submissions/${id}/archive`;
  },
};
