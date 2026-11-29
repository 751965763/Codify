package io.github.kevin.codify.web.dto.req;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/**
 * 创建/保存考试（试卷）基本信息请求。
 */
@Getter
@Setter
public class ExamSaveRequest {

    @NotBlank(message = "考试名称不能为空")
    private String name;

    /** 考试说明 */
    private String description;

    /** 前端提交「yyyy-MM-dd HH:mm:ss」（空格分隔），须显式指定反序列化格式（默认仅 ISO 'T'） */
    @NotNull(message = "考试开始时间不能为空")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime startTime;

    @NotNull(message = "考试结束时间不能为空")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime endTime;

    /** 考试时长（分钟） */
    @NotNull(message = "考试时长不能为空")
    @Min(value = 1, message = "考试时长至少 1 分钟")
    private Integer durationMin;

    /** 是否允许考试中重复连接主机（EXM-11 预留，默认 true） */
    private Boolean allowReconnect;
}
