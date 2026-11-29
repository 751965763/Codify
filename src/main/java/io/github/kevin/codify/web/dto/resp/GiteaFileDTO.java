package io.github.kevin.codify.web.dto.resp;

public record GiteaFileDTO(
        String branch,
        String commitId,
        String path,
        String sha,
        long size,
        boolean binary,
        String content) {
}
