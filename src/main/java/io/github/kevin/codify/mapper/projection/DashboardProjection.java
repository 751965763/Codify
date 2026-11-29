package io.github.kevin.codify.mapper.projection;

import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

public final class DashboardProjection {

    private DashboardProjection() {
    }

    @Getter
    @Setter
    public static class StudentCourseRow {
        private Long id;
        private String code;
        private String name;
        private Long assignmentCount;
        private Integer mySubmissions;
        private Integer snapshotCount;
        private Long helpCount;
    }

    @Getter
    @Setter
    public static class TeacherCourseRow {
        private Long id;
        private String code;
        private String name;
        private Long studentCount;
        private Long classCount;
        private Long assignmentCount;
        private Long helpPending;
    }

    @Getter
    @Setter
    public static class RecentSubmissionRow {
        private Long submissionId;
        private String assignmentTitle;
        private Integer attemptNo;
        private String gitCommit;
        private String status;
        private Integer score;
        private LocalDateTime submittedAt;
        private String studentName;
    }

    @Getter
    @Setter
    public static class HelpRow {
        private Long id;
        private String title;
        private String status;
        private String errorTags;
        private LocalDateTime createdAt;
        private String studentName;
    }

    @Getter
    @Setter
    public static class StudentSummaryRow {
        private Long submissionCount;
        private Long pendingHelp;
    }

    @Getter
    @Setter
    public static class StatusCountRow {
        private String name;
        private Long cnt;
    }
}
