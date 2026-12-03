package io.github.kevin.codify.web.dto.resp;

import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/** 作业 / 上机题模板文件元数据。 */
@Getter
@Setter
public class TaskTemplateFileDTO {

    private Long id;
    private String path;
    private Integer sizeBytes;
    /** true 表示二进制资源：编辑器只读，只能下载。 */
    private Boolean binary;
    private LocalDateTime updatedAt;
}
