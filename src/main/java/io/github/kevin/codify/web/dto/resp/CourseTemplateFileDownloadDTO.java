package io.github.kevin.codify.web.dto.resp;

import lombok.Getter;
import lombok.Setter;

/** 课程案例模板文件下载载荷。 */
@Getter
@Setter
public class CourseTemplateFileDownloadDTO {

    private String filename;
    private byte[] content;
}
