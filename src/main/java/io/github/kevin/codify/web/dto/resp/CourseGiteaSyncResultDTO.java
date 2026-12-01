package io.github.kevin.codify.web.dto.resp;

import java.util.List;

/** 课程仓库手动同步结果（幂等推送全部学生工作区 HEAD）。 */
public record CourseGiteaSyncResultDTO(
        int synced,
        int failed,
        List<String> errors) {
}
