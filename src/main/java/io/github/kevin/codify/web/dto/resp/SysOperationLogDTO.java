package io.github.kevin.codify.web.dto.resp;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/**
 * 操作日志 DTO，用于列表/导出展示。
 *
 * <p>包含所有展示字段，与 {@code sys_operation_log} 表字段一一对应。
 */
@Getter
@Setter
public class SysOperationLogDTO {

    private Long id;
    private String operUser;
    private String username;
    private String operPath;
    private String operType;
    private LocalDateTime operTime;
    private String operIp;
    private String userAgent;
    private String requestMethod;
    private Integer responseStatus;
    private Integer durationMs;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String operParam;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String beforeState;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String afterState;

    private LocalDateTime createdAt;
}
