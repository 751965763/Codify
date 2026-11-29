package io.github.kevin.codify.web.dto.resp;

import java.util.List;

public record GiteaTreeDTO(
        String branch,
        String commitId,
        List<File> files) {

    public record File(String path, String sha, long size) {
    }
}
