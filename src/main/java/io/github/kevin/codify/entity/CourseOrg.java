package io.github.kevin.codify.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/**
 * 课程-组织关联实体，对应数据库表 {@code course_org}。
 *
 * <p>组织为扁平单级（无父子树），关联 = 组织多选集合。
 * 关联后组织内用户自动写入 edu_enrollment 成为课程学生。
 */
@Getter
@Setter
@TableName("course_org")
public class CourseOrg {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("course_id")
    private Long courseId;

    @TableField("org_id")
    private Long orgId;

    @TableField("created_at")
    private LocalDateTime createdAt;
}
