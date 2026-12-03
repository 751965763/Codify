package io.github.kevin.codify.web.dto.resp;

import lombok.Getter;
import lombok.Setter;

/** 作业 / 上机题模板文件下载载荷。 */
@Getter
@Setter
public class TaskTemplateFileDownloadDTO {

    private String filename;
    private byte[] content;
}
