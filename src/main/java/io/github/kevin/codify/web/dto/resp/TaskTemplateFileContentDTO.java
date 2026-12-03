package io.github.kevin.codify.web.dto.resp;

import lombok.Getter;
import lombok.Setter;

/** 作业 / 上机题模板文件内容（二进制文件不返回 content，走下载接口）。 */
@Getter
@Setter
public class TaskTemplateFileContentDTO {

    private Long fileId;
    private String path;
    private Boolean binary;
    private String content;
}
