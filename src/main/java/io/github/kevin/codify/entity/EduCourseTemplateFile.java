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
 * 课程案例模板文件实体。
 *
 * <p>内容随记录存库（LONGBLOB）：与课程同生命周期，纳入数据库备份，
 * 不依赖容器目录或对象存储回退目录是否持久化。
 */
@Getter
@Setter
@TableName("edu_course_template_file")
public class EduCourseTemplateFile implements HasAudit {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("template_id")
    private Long templateId;

    /** 规范化相对路径（'/' 分隔，无 {@code ..} 与隐藏段）。 */
    @TableField("file_path")
    private String filePath;

    @TableField("content")
    private byte[] content;

    @TableField("size_bytes")
    private Integer sizeBytes;

    /**
     * 二进制资源：网页编辑器只读，仅供下载。
     *
     * <p>属性名必须与列名 {@code is_binary} 一致：MyBatis-Plus 在属性名与列名不同时
     * 会生成 {@code is_binary AS binary}，而 {@code binary} 是 MySQL 保留字且不会被
     * 自动加反引号，导致 selectById / updateById 抛 SQLSyntaxErrorException。
     */
    @TableField("is_binary")
    private Boolean isBinary;

    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(value = "updated_at", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
