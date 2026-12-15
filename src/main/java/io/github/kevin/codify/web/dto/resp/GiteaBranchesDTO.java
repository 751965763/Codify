package io.github.kevin.codify.web.dto.resp;

import java.util.List;

public record GiteaBranchesDTO(
        boolean enabled,
        String repositoryUrl,
        List<Branch> branches) {

    public record Branch(
            Long studentId,
            /** 学生展示名（昵称优先，缺失时回退用户名，再回退 ID），供教师直接识人 */
            String studentName,
            String giteaUsername,
            String name,
            String commitId,
            String commitMessage,
            String committedAt,
            String webUrl) {
    }
}
