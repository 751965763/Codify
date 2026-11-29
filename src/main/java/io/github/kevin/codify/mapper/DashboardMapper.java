package io.github.kevin.codify.mapper;

import io.github.kevin.codify.mapper.projection.DashboardProjection.HelpRow;
import io.github.kevin.codify.mapper.projection.DashboardProjection.RecentSubmissionRow;
import io.github.kevin.codify.mapper.projection.DashboardProjection.StatusCountRow;
import io.github.kevin.codify.mapper.projection.DashboardProjection.StudentCourseRow;
import io.github.kevin.codify.mapper.projection.DashboardProjection.StudentSummaryRow;
import io.github.kevin.codify.mapper.projection.DashboardProjection.TeacherCourseRow;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface DashboardMapper {

    List<StudentCourseRow> selectStudentCourses(@Param("userId") Long userId);

    StudentSummaryRow selectStudentSummary(@Param("userId") Long userId,
                                           @Param("pendingStatus") String pendingStatus);

    List<RecentSubmissionRow> selectStudentRecentSubmissions(@Param("userId") Long userId,
                                                             @Param("limit") int limit);

    List<HelpRow> selectStudentRecentHelp(@Param("userId") Long userId, @Param("limit") int limit);

    List<TeacherCourseRow> selectTeacherCourses(@Param("userId") Long userId,
                                                @Param("pendingStatus") String pendingStatus);

    long countTeacherStudents(@Param("userId") Long userId);

    List<HelpRow> selectTeacherRecentHelp(@Param("userId") Long userId, @Param("limit") int limit);

    List<StatusCountRow> selectTeacherHelpStatus(@Param("userId") Long userId);

    List<RecentSubmissionRow> selectTeacherRecentSubmissions(@Param("userId") Long userId,
                                                             @Param("limit") int limit);
}
