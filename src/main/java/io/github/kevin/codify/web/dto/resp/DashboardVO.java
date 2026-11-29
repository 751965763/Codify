package io.github.kevin.codify.web.dto.resp;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/** Role-aware dashboard aggregate. */
public record DashboardVO(String role, String nickname, StudentBlock student,
                          TeacherBlock teacher, AdminBlock admin) {

    public record StudentCourse(Long id, String code, String name, Long assignmentCount,
                                Integer mySubmissions, Integer snapshotCount, Long helpCount) {
    }

    public record RecentSubmission(Long submissionId, String assignmentTitle, Integer attemptNo,
                                   String gitCommit, String status, Integer score,
                                   LocalDateTime submittedAt, String studentName) {
    }

    public record HelpItem(Long id, String title, String status, String errorTags,
                           LocalDateTime createdAt, String studentName) {
    }

    public record TeacherCourse(Long id, String code, String name, Long studentCount,
                                Long classCount, Long assignmentCount, Long helpPending) {
    }

    public record StudentBlock(List<StudentCourse> courses, List<RecentSubmission> recentSubmissions,
                               List<HelpItem> myHelpRequests, long mySubmissionTotal,
                               long pendingHelp) {
    }

    public record TeacherBlock(List<TeacherCourse> courses, List<HelpItem> recentHelpRequests,
                               Map<String, Long> helpByStatus, List<RecentSubmission> recentSubmissions,
                               long studentTotal) {
    }

    public record AdminBlock(long userCount, long courseCount, long snapshotCount,
                             long helpPending, long workspaceCount) {
    }
}
