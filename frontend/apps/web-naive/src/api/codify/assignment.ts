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
    status: 'LATE' | 'SUBMITTED';
    studentId: number;
    submittedAt: string;
    username: string;
  }

  export interface SubmitResult {
    attemptNo: number;
    gitCommit: string;
    message: string;
    snapshotId: number;
    status: 'LATE' | 'SUBMITTED';
    submissionId: number;
  }

  export interface GiteaBranch {
    studentId: number;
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
  /** 课程下作业列表（附带当前用户提交次数；后端为 {assignment, attemptCount} 嵌套结构，此处扁平化） */
  async listByCourse(courseId: number) {
    const rows = await requestClient.get<
      { assignment: AssignmentApi.AssignmentDTO; attemptCount: number }[]
    >('/v1/assignments', { params: { courseId } });
    return (rows ?? []).map((row) => ({
      ...row.assignment,
      attemptCount: row.attemptCount,
    })) as AssignmentApi.AssignmentWithCount[];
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

  /** 当前作业在学生 Gitea 分支上的最新代码 */
  listGiteaBranches(assignmentId: number) {
    return requestClient.get<AssignmentApi.GiteaBranches>(
      `/v1/assignments/${assignmentId}/gitea/branches`,
    );
  },

  giteaTree(assignmentId: number, branch: string) {
    return requestClient.get<AssignmentApi.GiteaTree>(
      `/v1/assignments/${assignmentId}/gitea/tree`,
      { params: { branch } },
    );
  },

  giteaFile(assignmentId: number, branch: string, path: string) {
    return requestClient.get<AssignmentApi.GiteaFile>(
      `/v1/assignments/${assignmentId}/gitea/file`,
      { params: { branch, path } },
    );
  },

  /** 学生提交作业（FR-05-02：返回 commit 号与提交序号） */
  submit(assignmentId: number, lateReason?: string) {
    return requestClient.post<AssignmentApi.SubmitResult>('/v1/submissions', {
      assignmentId,
      lateReason,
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
