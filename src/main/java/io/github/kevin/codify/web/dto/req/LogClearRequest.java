package io.github.kevin.codify.web.dto.req;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/**
 * 操作日志清理请求。
 *
 * <p>按时间范围批量删除操作日志。startDate/endDate 均为必填。
 *
 * <p>startDate 与 endDate 接受的字符串格式均为 {@code yyyy-MM-dd HH:mm:ss}（空格分隔），
 * 与前端 {@code fmt()} 及 {@code SysOperationLogServiceImpl.DTF} 保持一致。
 */
@Getter
@Setter
public class LogClearRequest {

    /** 清理开始时间（含），格式 {@code yyyy-MM-dd HH:mm:ss} */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime startDate;

    /** 清理结束时间（含），格式 {@code yyyy-MM-dd HH:mm:ss} */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime endDate;
}
