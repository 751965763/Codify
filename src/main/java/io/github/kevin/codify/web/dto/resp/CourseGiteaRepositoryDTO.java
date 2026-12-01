package io.github.kevin.codify.web.dto.resp;

/** 课程版本库信息；enabled=false 表示 Gitea 集成未启用，其余字段为空。 */
public record CourseGiteaRepositoryDTO(
        boolean enabled,
        String organization,
        String repository,
        String webUrl,
        int branchCount) {
}
