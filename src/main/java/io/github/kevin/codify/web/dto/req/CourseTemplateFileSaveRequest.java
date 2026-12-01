package io.github.kevin.codify.web.dto.req;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

/** 网页编辑器保存模板文本文件。 */
@Getter
@Setter
public class CourseTemplateFileSaveRequest {

    /** 允许空串（清空文件），但不允许缺省，避免误覆盖为二进制空值。 */
    @NotNull(message = "文件内容不能为空")
    private String content;
}
