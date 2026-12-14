import { requestClient } from '#/api/request';

export namespace TeacherStatsApi {
  export interface ClassOption {
    id: number;
    name: string;
  }

  export interface ChapterRate {
    chapterId: number;
    chapterName: string;
    completionRate: number;
  }

  export interface ScoreBucket {
    label: string;
    count: number;
  }

  /** 提交趋势点：近 7/30 天按日，本学期/全部时间按月。 */
  export interface TrendPoint {
    date: string;
    lateCount: number;
    submissions: number;
  }

  export interface Summary {
    classId: null | number;
    className: null | string;
    courseId: number;
    courseName: null | string;
    exam: {
      attendanceRate: number;
      avgScore: number;
      distribution: ScoreBucket[];
      maxScore: number;
      minScore: number;
      passRate: number;
      scoredCount: number;
    };
    overview: {
      activeCount: number;
      studentCount: number;
    };
    passLine: number;
    practice: {
      avgSubmissions: number;
      lateCount: number;
      submissionCount: number;
    };
    progress: {
      chapterCompletionRate: number;
      chapters: ChapterRate[];
    };
    range: null | string;
    trend: TrendPoint[];
  }
}

export const teacherStatsApi = {
  summary(params: {
    classId?: null | number;
    courseId?: null | number;
    examId?: null | number;
    range?: string;
  }) {
    return requestClient.get<TeacherStatsApi.Summary>(
      '/v1/teacher/stats/summary',
      { params },
    );
  },

  classes(courseId?: number) {
    return requestClient.get<TeacherStatsApi.ClassOption[]>(
      '/v1/teacher/stats/classes',
      { params: { courseId } },
    );
  },
};
