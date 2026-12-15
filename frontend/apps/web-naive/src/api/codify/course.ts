import { requestClient } from '#/api/request';

/**
 * 课程组织 API（SRS 12 章 /api/v1/courses）。
 * 数据范围由后端按角色决定：学生=选课、教师=任课、超管=全部。
 */
export namespace CourseApi {
  export interface CourseDTO {
    classCount: number;
    code: string;
    /** 课程封面图片地址；为空时前端按课程名/ID 回退预设封面 */
    cover?: null | string;
    createdAt: string;
    description: null | string;
    id: number;
    /** IDE 模式：MONACO=内置编辑器 / CODE_SERVER=容器化 VS Code */
    ideMode: 'CODE_SERVER' | 'MONACO';
    learning?: boolean;
    name: string;
    status: number;
    studentCount: number;
    term: null | string;
    templateType: 'EMPTY' | 'JQUERY' | 'VUE';
    teaching?: boolean;
  }

  export interface CourseCreateRequest {
    code: string;
    cover?: string;
    description?: string;
    ideMode?: 'CODE_SERVER' | 'MONACO';
    name: string;
    term?: string;
    templateType?: 'EMPTY' | 'JQUERY' | 'VUE';
  }

  export interface CourseUpdateRequest {
    cdnAllowlist?: null | string;
    /** 空串表示清除封面（回退预设封面），不传表示不更新 */
    cover?: null | string;
    description?: string;
    ideMode?: 'CODE_SERVER' | 'MONACO';
    name?: string;
    previewBase?: null | string;
    status?: number;
    term?: string;
    templateType?: 'EMPTY' | 'JQUERY' | 'VUE';
  }

  /** 新建/编辑课程弹窗提交的统一表单载荷（cover 为空串表示清除封面）。 */
  export interface CourseFormPayload {
    code: string;
    cover: string;
    description: string;
    ideMode: 'CODE_SERVER' | 'MONACO';
    name: string;
    term: string;
    templateType: 'EMPTY' | 'JQUERY' | 'VUE';
  }

  export interface ClassDTO {
    courseId: number;
    createdAt: string;
    id: number;
    name: string;
    studentCount: number;
    term: null | string;
  }

  export interface ClassCreateRequest {
    name: string;
    term?: string;
  }

  export interface ClassUpdateRequest {
    name: string;
    term?: string;
  }

  export interface EnrollmentDTO {
    classId: null | number;
    className: null | string;
    enrolledAt: string;
    id: number;
    nickname: null | string;
    userId: number;
    username: string;
  }

  export interface EnrollImportRequest {
    classId?: null | number;
    /** 一行一个用户名（CSV：学号,用户名 支持两列，取第二列） */
    usernames: string[];
  }

  export interface EnrollImportResult {
    imported: number;
    notFound: string[];
    skipped: string[];
  }

  /** 课程关联组织（含成员数） */
  export interface CourseOrgDTO {
    orgId: number;
    orgName: string;
    orgCode: null | string;
    /** 组织内启用用户数（潜在学生数） */
    memberCount: number;
  }

  /** 课程版本库信息（Gitea，与课程为推导式 1:1 映射）；enabled=false 表示集成未启用 */
  export interface GiteaRepositoryDTO {
    branchCount: number;
    enabled: boolean;
    organization: string;
    repository: string;
    webUrl: string;
  }

  /** 课程下学生分支（workspace-u{userId}） */
  export interface GiteaBranchDTO {
    commitId: string;
    committedAt: string;
    message: string;
    name: string;
    webUrl: string;
  }

  /** 课程仓库手动同步结果 */
  export interface GiteaSyncResultDTO {
    errors: string[];
    failed: number;
    synced: number;
  }

  /** 管理端课程工作区行 */
  export interface WorkspaceManageDTO {
    id: number;
    userId: number;
    studentName: null | string;
    username: null | string;
    namespace: string;
    sizeBytes: number;
    lastActiveAt: null | string;
    createdAt: null | string;
    /** 作业提交数（删除工作区不删除提交，仅作风险提示） */
    submissionCount: number;
    snapshotCount: number;
  }
}

export const courseApi = {
  /** 当前用户可见课程 */
  listVisibleCourses() {
    return requestClient.get<CourseApi.CourseDTO[]>('/v1/courses');
  },

  create(data: CourseApi.CourseCreateRequest) {
    return requestClient.post<CourseApi.CourseDTO>('/v1/courses', data);
  },

  update(id: number, data: CourseApi.CourseUpdateRequest) {
    return requestClient.put<CourseApi.CourseDTO>(`/v1/courses/${id}`, data);
  },

  remove(id: number) {
    return requestClient.delete<void>(`/v1/courses/${id}`);
  },

  listClasses(courseId: number) {
    return requestClient.get<CourseApi.ClassDTO[]>(
      `/v1/courses/${courseId}/classes`,
    );
  },

  addClass(courseId: number, data: CourseApi.ClassCreateRequest) {
    return requestClient.post<CourseApi.ClassDTO>(
      `/v1/courses/${courseId}/classes`,
      data,
    );
  },

  updateClass(
    courseId: number,
    classId: number,
    data: CourseApi.ClassUpdateRequest,
  ) {
    return requestClient.put<CourseApi.ClassDTO>(
      `/v1/courses/${courseId}/classes/${classId}`,
      data,
    );
  },

  removeClass(courseId: number, classId: number) {
    return requestClient.delete<void>(
      `/v1/courses/${courseId}/classes/${classId}`,
    );
  },

  listEnrollments(courseId: number) {
    return requestClient.get<CourseApi.EnrollmentDTO[]>(
      `/v1/courses/${courseId}/enrollments`,
    );
  },

  importEnrollments(courseId: number, data: CourseApi.EnrollImportRequest) {
    return requestClient.post<CourseApi.EnrollImportResult>(
      `/v1/courses/${courseId}/enrollments/import`,
      data,
    );
  },

  removeEnrollment(courseId: number, enrollmentId: number) {
    return requestClient.delete<void>(
      `/v1/courses/${courseId}/enrollments/${enrollmentId}`,
    );
  },

  /** 课程已关联组织列表 */
  listCourseOrgs(courseId: number) {
    return requestClient.get<CourseApi.CourseOrgDTO[]>(
      `/v1/courses/${courseId}/orgs`,
    );
  },

  /**
   * 设置课程关联组织，返回新增学生数。
   * classId 非空时，同步把课程内尚未编班的学生编入该班级（修复组织关联后班级人数为 0）。
   */
  setCourseOrgs(courseId: number, orgIds: number[], classId?: null | number) {
    return requestClient.put<number>(`/v1/courses/${courseId}/orgs`, {
      classId: classId ?? null,
      orgIds,
    });
  },

  // ===================== 课程版本库（Gitea） =====================

  /** 课程仓库信息（组织/仓库/地址/分支数） */
  giteaRepository(courseId: number) {
    return requestClient.get<CourseApi.GiteaRepositoryDTO>(
      `/v1/courses/${courseId}/gitea/repository`,
    );
  },

  /** 课程下全部学生分支 */
  giteaBranches(courseId: number) {
    return requestClient.get<CourseApi.GiteaBranchDTO[]>(
      `/v1/courses/${courseId}/gitea/branches`,
    );
  },

  /** 手动同步：幂等推送课程下全部学生工作区到各自分支 */
  giteaSync(courseId: number) {
    return requestClient.post<CourseApi.GiteaSyncResultDTO>(
      `/v1/courses/${courseId}/gitea/sync`,
    );
  },

  // ===================== 课程工作区管理 =====================

  /** 课程下全部工作区（含提交计数） */
  listWorkspaces(courseId: number) {
    return requestClient.get<CourseApi.WorkspaceManageDTO[]>(
      `/v1/courses/${courseId}/workspaces`,
    );
  },

  /** 删除单个工作区运行目录与记录（提交/成绩/附件保留） */
  deleteWorkspace(courseId: number, workspaceId: number) {
    return requestClient.delete<void>(
      `/v1/courses/${courseId}/workspaces/${workspaceId}`,
    );
  },

  /** 清空课程下全部工作区，返回删除数量 */
  clearWorkspaces(courseId: number) {
    return requestClient.delete<number>(
      `/v1/courses/${courseId}/workspaces`,
    );
  },
};
