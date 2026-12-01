package io.github.kevin.codify.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.codify.entity.CodeSubmission;
import io.github.kevin.codify.mapper.projection.AssignmentAttemptCount;
import io.github.kevin.codify.mapper.projection.SubmissionDetailRow;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** CodeSubmission Mapper。 */
@Mapper
public interface CodeSubmissionMapper extends BaseMapper<CodeSubmission> {

    /** 查询工作区最近一次提交。 */
    CodeSubmission selectLatest(@Param("workspaceId") Long workspaceId,
                                @Param("limit") int limit);

    List<SubmissionDetailRow> selectDetailsByAssignment(@Param("assignmentId") Long assignmentId);

    List<SubmissionDetailRow> selectDetailsByAssignmentAndStudent(@Param("assignmentId") Long assignmentId,
                                                                  @Param("studentId") Long studentId);

    List<Long> selectStudentIdsByAssignment(@Param("assignmentId") Long assignmentId);

    SubmissionDetailRow selectDetailById(@Param("id") Long id);

    List<AssignmentAttemptCount> countAttemptsByCourseAndUser(@Param("courseId") Long courseId,
                                                              @Param("userId") Long userId);
}
