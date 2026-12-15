package io.github.kevin.codify.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.github.kevin.codify.common.HasAudit;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/**
 * 课程实体（SRS edu_course）。模板类型见 {@link io.github.kevin.codify.workspace.CourseTemplateType}。
 */
@Getter
@Setter
@TableName("edu_course")
public class EduCourse implements HasAudit {

    /** 课程模板：Vue CDN 模板。 */
    public static final String TEMPLATE_VUE = "VUE";
    /** 课程模板：jQuery 模板。 */
    public static final String TEMPLATE_JQUERY = "JQUERY";
    /** 课程模板：空白项目。 */
    public static final String TEMPLATE_EMPTY = "EMPTY";

    /** IDE 模式：内置 Monaco 编辑器（默认）。 */
    public static final String IDE_MONACO = "MONACO";
    /** IDE 模式：容器化 code-server（学生可执行 npm / vite 等命令）。 */
    public static final String IDE_CODE_SERVER = "CODE_SERVER";

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("code")
    private String code;

    @TableField("name")
    private String name;

    @TableField("description")
    private String description;

    /** 课程封面图片地址（预设图或上传图片 URL）；NULL 由前端按课程名/ID 回退预设封面。 */
    @TableField("cover")
    private String cover;

    @TableField("term")
    private String term;

    @TableField("template_type")
    private String templateType;

    /** IDE 模式：MONACO / CODE_SERVER（NULL 视为 MONACO）。 */
    @TableField("ide_mode")
    private String ideMode;

    /** CDN 白名单 JSON 数组；NULL 用全局默认。 */
    @TableField("cdn_allowlist")
    private String cdnAllowlist;

    /** 预览域基名；NULL 用全局 codify.preview.url-template。 */
    @TableField("preview_base")
    private String previewBase;

    @TableField("status")
    private Integer status = 1;

    @TableField("created_by")
    private Long createdBy;

    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(value = "updated_at", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
