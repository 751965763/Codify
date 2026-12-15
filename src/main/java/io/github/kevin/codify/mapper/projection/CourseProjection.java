package io.github.kevin.codify.mapper.projection;

import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/** 课程组织查询的内部 SQL 投影，不进入公共 Service 签名。 */
public final class CourseProjection {

    private CourseProjection() {
    }

    @Getter
    @Setter
    public static class CourseRow {
        private Long id;
        private String code;
        private String name;
        private String description;
        private String cover;
        private String term;
        private String templateType;
        private String ideMode;
        private Integer status;
        private Long studentCount;
        private Long classCount;
        private LocalDateTime createdAt;
        private Boolean teaching;
        private Boolean learning;
    }

    @Getter
    @Setter
    public static class ClassRow {
        private Long id;
        private Long courseId;
        private String name;
        private String term;
        private Long studentCount;
        private LocalDateTime createdAt;
    }

    @Getter
    @Setter
    public static class EnrollmentRow {
        private Long id;
        private Long userId;
        private String username;
        private String nickname;
        private Long classId;
        private String className;
        private LocalDateTime enrolledAt;
    }

    @Getter
    @Setter
    public static class ImportUserRow {
        private String requestedUsername;
        private Long id;
        private String username;
        private Boolean alreadyEnrolled;
    }

    @Getter
    @Setter
    public static class OrgRow {
        private Long orgId;
        private String orgName;
        private String orgCode;
        private Long memberCount;
    }
}
