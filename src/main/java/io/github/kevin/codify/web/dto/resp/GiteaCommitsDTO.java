package io.github.kevin.codify.web.dto.resp;

import java.util.List;

public record GiteaCommitsDTO(String branch, String webUrl, List<Commit> commits) {

    public record Commit(String commitId, String message, String committedAt, String webUrl) {
    }
}
