package io.github.kevin.codify.mapper.projection;

import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/** 学生分组查询的内部 SQL 投影，不进入公共 Service 签名。 */
public final class StudentGroupProjection {

    private StudentGroupProjection() {
    }

    @Getter
    @Setter
    public static class GroupRow {
        private Long id;
        private Long courseId;
        private Long classId;
        private String className;
        private String name;
        private String description;
        private Long leaderUserId;
        private String leaderName;
        private Long memberCount;
        private Integer status;
        private LocalDateTime createdAt;
    }

    @Getter
    @Setter
    public static class MemberRow {
        private Long userId;
        private String username;
        private String nickname;
        private String memberRole;
        private Long classId;
        private String className;
        private LocalDateTime joinedAt;
    }

    @Getter
    @Setter
    public static class UngroupedStudentRow {
        private Long userId;
        private String username;
        private String nickname;
        private Long classId;
        private String className;
    }
}
