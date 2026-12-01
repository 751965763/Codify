package io.github.kevin.codify.workspace;

import lombok.Getter;
import lombok.Setter;
import org.springframework.stereotype.Component;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 课程案例模板配额（codify.course-template.*）。
 *
 * <p>上限与既有通道对齐：单文件不超过工作区单文件上限（模板最终要落进学生工作区），
 * 整套总字节不超过 multipart / nginx 的 15MB 请求体上限，文件数收紧到 200。
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "codify.course-template")
public class CourseTemplateProperties {

    /** 单文件字节上限，默认 5MB（与 codify.workspace.max-file-bytes 一致）。 */
    private long maxFileBytes = 5L * 1024 * 1024;

    /** 单套模板总字节上限，默认 15MB（与 spring.servlet.multipart.max-request-size 一致）。 */
    private long maxTotalBytes = 15L * 1024 * 1024;

    /** 单套模板文件数上限。 */
    private int maxFiles = 200;
}
