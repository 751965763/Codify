package io.github.kevin.codify.mapper.projection;

import lombok.Getter;
import lombok.Setter;

/** 作业发布范围的内部 SQL 投影，不进入公共 Service 签名。 */
public final class AssignmentTargetProjection {

    private AssignmentTargetProjection() {
    }

    /** 一条范围记录，附带目标显示名（班级名 / 小组名 / 学生姓名）。 */
    @Getter
    @Setter
    public static class TargetRow {
        private Long assignmentId;
        private String targetType;
        private Long targetId;
        private String targetName;
    }

    /** 学生在某课程内的归属（班级 / 小组），用于判定发布范围可见性。 */
    @Getter
    @Setter
    public static class StudentScopeRow {
        private Long userId;
        private Long classId;
        private Long groupId;
        private String groupName;
    }
}
