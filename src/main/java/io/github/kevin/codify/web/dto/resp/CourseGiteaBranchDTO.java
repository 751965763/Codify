package io.github.kevin.codify.web.dto.resp;

/** 课程版本库的一个学生分支（workspace-u{userId}）。 */
public record CourseGiteaBranchDTO(
        String name,
        String commitId,
        String message,
        String committedAt,
        String webUrl) {
}
