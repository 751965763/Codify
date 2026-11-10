package io.github.kevin.shellforge.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/**
 * 水印配置实体，对应数据库表 {@code sys_watermark_config}。
 *
 * <p>单行配置表，系统全局仅一组配置。应用层通过 id=1 的 UPSERT 保证单行。
 * 替代原前端 localStorage preferences 存储方式，改为数据库集中管理。
 */
@Getter
@Setter
@TableName("sys_watermark_config")
public class WatermarkConfig {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 是否启用水印：1=启用 0=禁用 */
    @TableField("enabled")
    private Integer enabled;

    /** 水印文本内容 */
    @TableField("content")
    private String content;

    /** 文字颜色（rgba 字符串，如 rgba(0,0,0,0.12)） */
    @TableField("font_color")
    private String fontColor;

    /** 字号（带 px 单位，如 16px） */
    @TableField("font_size")
    private String fontSize;

    /** 水印行数（gridLayoutOptions.rows，rows 为 MySQL 保留字需反引号） */
    @TableField("`rows`")
    private Integer rows;

    /** 旋转角度：0=水平, 30=对角, -30=反向对角, 90=垂直 */
    @TableField("rotate")
    private Integer rotate;

    /** 不透明度 0.00-1.00 */
    @TableField("global_alpha")
    private BigDecimal globalAlpha;

    @TableField("created_at")
    private LocalDateTime createdAt;

    @TableField("updated_at")
    private LocalDateTime updatedAt;
}
