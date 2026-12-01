package io.github.kevin.codify.web.dto.resp;

import java.time.LocalDateTime;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/** 课程案例模板 DTO（含文件元数据列表，不含文件内容）。 */
@Getter
@Setter
public class CourseTemplateDTO {

    private Long id;
    private Long courseId;
    private String entryPath;
    private Integer status;
    private Integer fileCount;
    private Long totalBytes;
    private LocalDateTime updatedAt;
    private List<CourseTemplateFileDTO> files;
}
