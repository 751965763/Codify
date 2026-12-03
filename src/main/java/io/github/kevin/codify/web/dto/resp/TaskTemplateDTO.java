package io.github.kevin.codify.web.dto.resp;

import java.time.LocalDateTime;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/** 作业 / 上机题模板 DTO（含文件元数据列表，不含文件内容）。 */
@Getter
@Setter
public class TaskTemplateDTO {

    private Long id;
    private String ownerType;
    private Long ownerId;
    /** 是否已配置模板（false 时前端应禁用编辑/上传，避免对空模板操作 404）。 */
    private Boolean configured;
    private String entryPath;
    private Integer status;
    private Integer fileCount;
    private Long totalBytes;
    private LocalDateTime updatedAt;
    private List<TaskTemplateFileDTO> files;
}
