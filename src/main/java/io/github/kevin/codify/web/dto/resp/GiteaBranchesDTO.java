package io.github.kevin.codify.web.dto.resp;

import java.util.List;

public record GiteaBranchesDTO(
        boolean enabled,
        String repositoryUrl,
        List<Branch> branches) {

    public record Branch(
            Long studentId,
            String giteaUsername,
            String name,
            String commitId,
            String commitMessage,
            String committedAt,
            String webUrl) {
    }
}
