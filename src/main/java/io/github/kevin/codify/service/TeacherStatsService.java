package io.github.kevin.codify.service;

import io.github.kevin.codify.web.vo.TeacherStatsVO.ClassOptionVO;
import io.github.kevin.codify.web.vo.TeacherStatsVO.TeacherStatsSummaryVO;
import java.util.List;

/** 教师班级视图统计契约。 */
public interface TeacherStatsService {

    /**
     * 汇总教师指定课程/班级的 P0 指标。
     *
     * @param courseId 课程 id，为空时取教师首门任课课程
     * @param classId 班级 id，为空时汇总全部班级
     * @param range 时间范围（7d/30d/term，其余为不限）
     * @param examId 考试 id，为空时统计时间窗内全部正式考试
     * @throws io.github.kevin.codify.common.BusinessException 越权或无任课课程时抛出
     */
    TeacherStatsSummaryVO summary(Long courseId, Long classId, String range, Long examId);

    /** 教师任课课程下的班级选项。 */
    List<ClassOptionVO> listClasses(Long courseId);
}
