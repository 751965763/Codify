package io.github.kevin.codify.web.dto.req;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** 创建课程请求。 */
@Getter
@Setter
public class CourseCreateRequest {

    @NotBlank(message = "课程编号不能为空")
    @Pattern(regexp = "^[A-Za-z0-9-]{2,32}$", message = "课程编号仅允许字母/数字/连字符，2-32 位")
    private String code;

    @NotBlank(message = "课程名称不能为空")
    @Size(max = 128)
    private String name;

    @Size(max = 512)
    private String description;

    /** 课程封面图片地址（预设图或上传图片 URL）；留空由前端按课程名/ID 回退预设封面。 */
    @Size(max = 512)
    private String cover;

    @Size(max = 32)
    private String term;

    /** VUE / JQUERY / EMPTY。 */
    @Pattern(regexp = "^(VUE|JQUERY|EMPTY)$", message = "模板类型仅支持 VUE/JQUERY/EMPTY")
    private String templateType = "VUE";

    /** IDE 模式：MONACO（默认）/ CODE_SERVER（容器化 VS Code，可运行 npm/vite）。 */
    @Pattern(regexp = "^(MONACO|CODE_SERVER)$", message = "IDE 模式仅支持 MONACO/CODE_SERVER")
    private String ideMode = "MONACO";

    @Size(max = 2048)
    private String cdnAllowlist;
}
