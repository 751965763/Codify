package io.github.kevin.codify.workspace;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "codify.gitea")
public class GiteaProperties {

    private boolean enabled;
    private String apiUrl = "http://gitea:3000/api/v1";
    private String webUrl = "http://192.168.189.131:8090/gitea";
    private String adminToken = "";
    private String orgPrefix = "codify";
    private String repoPrefix = "course";
    private boolean syncOnManual;
}
