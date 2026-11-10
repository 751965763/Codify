package io.github.kevin.shellforge.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

/**
 * 考试发布组织范围实体，对应数据库表 {@code exam_org}。
 *
 * <p>组织为扁平单级（无父子树），发布范围 = 组织多选集合，不做子树展开。
 */
@Getter
@Setter
@TableName("exam_org")
public class ExamOrg {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("exam_id")
    private Long examId;

    @TableField("org_id")
    private Long orgId;
}
