package io.github.kevin.shellforge.web.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.Setter;

/**
 * 水印配置保存请求。
 *
 * <p>由管理页提交，后端校验后 UPSERT 到 sys_watermark_config 表（id=1）。
 */
@Getter
@Setter
public class WatermarkConfigUpdateRequest {

    /** 是否启用：1=启用 0=禁用，默认 1 */
    private Integer enabled;

    @NotBlank(message = "水印内容不能为空")
    private String content;

    @NotBlank(message = "文字颜色不能为空")
    private String fontColor;

    @NotBlank(message = "字号不能为空")
    private String fontSize;

    @NotNull(message = "行数不能为空")
    @Min(value = 1, message = "行数至少为1")
    @Max(value = 10, message = "行数最多为10")
    private Integer rows;

    @NotNull(message = "旋转角度不能为空")
    private Integer rotate;

    /** 不透明度 0-1 */
    private BigDecimal globalAlpha;
}
