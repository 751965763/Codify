import { requestClient } from '#/api/request';

/**
 * 课程组织 API（SRS 12 章 /api/v1/courses）。
 * 数据范围由后端按角色决定：学生=选课、教师=任课、超管=全部。
 */
export namespace CourseApi {
  export interface CourseDTO {
    classCount: number;
    code: string;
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
    description?: string;
    ideMode?: 'CODE_SERVER' | 'MONACO';
    name: string;
    term?: string;
    templateType?: 'EMPTY' | 'JQUERY' | 'VUE';
  }

  export interface CourseUpdateRequest {
    cdnAllowlist?: null | string;
    description?: string;
    ideMode?: 'CODE_SERVER' | 'MONACO';
    name?: string;
    previewBase?: null | string;
    status?: number;
    term?: string;
    templateType?: 'EMPTY' | 'JQUERY' | 'VUE';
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

  /** 设置课程关联组织，返回新增学生数 */
  setCourseOrgs(courseId: number, orgIds: number[]) {
    return requestClient.put<number>(`/v1/courses/${courseId}/orgs`, { orgIds });
  },
};
