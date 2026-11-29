package io.github.kevin.codify.web.dto.resp;

/** Browser-visible Gitea repository; null when the optional integration is disabled. */
public record GiteaRepositoryDTO(String organization, String repository, String webUrl) {
}
