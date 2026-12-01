package io.github.kevin.codify.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** 图片上传配置（codify.upload.*）。 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "codify.upload")
public class UploadProperties {

    /** 上传根目录；上传接口与 /uploads/** 静态资源映射共用此配置。 */
    private String dir = "target/upload";
}
