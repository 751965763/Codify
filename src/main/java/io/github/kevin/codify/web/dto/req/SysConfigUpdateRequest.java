package io.github.kevin.codify.web.dto.req;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** 平台单项配置更新请求。 */
@Getter
@Setter
public class SysConfigUpdateRequest {

    @NotBlank(message = "配置键不能为空")
    @Size(max = 128, message = "配置键长度不能超过128个字符")
    private String key;

    /** 允许清空配置；null 与空字符串均由 Service 归一为空字符串。 */
    @Size(max = 8192, message = "配置值长度不能超过8192个字符")
    private String value;
}
