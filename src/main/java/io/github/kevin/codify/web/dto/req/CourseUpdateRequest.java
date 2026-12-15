package io.github.kevin.codify.web.dto.req;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** 更新课程请求（字段可选，null 不更新）。 */
@Getter
@Setter
public class CourseUpdateRequest {

    @Size(max = 128)
    private String name;

    @Size(max = 512)
    private String description;

    /** 课程封面图片地址；空串表示清除（回退预设封面），null 表示不更新。 */
    @Size(max = 512)
    private String cover;

    @Size(max = 32)
    private String term;

    /** VUE / JQUERY / EMPTY。 */
    @Pattern(regexp = "^(VUE|JQUERY|EMPTY)$", message = "模板类型仅支持 VUE/JQUERY/EMPTY")
    private String templateType;

    /** IDE 模式：MONACO / CODE_SERVER。 */
    @Pattern(regexp = "^(MONACO|CODE_SERVER)$", message = "IDE 模式仅支持 MONACO/CODE_SERVER")
    private String ideMode;

    /** CDN 白名单 JSON 字符串；空串表示恢复默认。 */
    @Size(max = 2048)
    private String cdnAllowlist;

    /** 预览域基名覆盖。 */
    private String previewBase;

    /** 1 启用 0 归档。 */
    private Integer status;
}
