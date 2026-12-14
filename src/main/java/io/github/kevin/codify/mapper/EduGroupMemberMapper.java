package io.github.kevin.codify.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.github.kevin.codify.entity.EduGroupMember;
import io.github.kevin.codify.mapper.projection.StudentGroupProjection.MemberRow;
import io.github.kevin.codify.mapper.projection.StudentGroupProjection.UngroupedStudentRow;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 小组成员 Mapper。 */
@Mapper
public interface EduGroupMemberMapper extends BaseMapper<EduGroupMember> {

    /** 小组成员明细（含账号、昵称、班级）。 */
    List<MemberRow> selectMemberRows(@Param("groupId") Long groupId);

    /** 课程内尚未分组的选课学生。 */
    List<UngroupedStudentRow> selectUngroupedStudents(@Param("courseId") Long courseId);

    /** 给定用户中，已属于该课程任一小组的用户ID。 */
    List<Long> selectGroupedUserIds(@Param("courseId") Long courseId,
                                    @Param("userIds") List<Long> userIds);
}
