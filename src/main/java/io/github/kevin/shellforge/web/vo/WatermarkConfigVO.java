package io.github.kevin.shellforge.web.vo;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/**
 * 水印配置返回 VO。
 *
 * <p>返回给前端（包括非管理员），用于在页面加载时应用水印。
 */
@Getter
@Setter
public class WatermarkConfigVO {

    private Long id;

    /** 是否启用：1=启用 0=禁用 */
    private Integer enabled;

    private String content;

    private String fontColor;

    private String fontSize;

    private Integer rows;

    private Integer rotate;

    private BigDecimal globalAlpha;

    private LocalDateTime updatedAt;
}
