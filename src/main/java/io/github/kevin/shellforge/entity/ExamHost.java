package io.github.kevin.shellforge.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

/**
 * 考试可用主机范围实体，对应数据库表 {@code exam_host}。
 *
 * <p>某场考试的 exam_host 为空 = 学生自选任意主机（与练习一致）并在
 * {@link ExamAnswer#getAnsweredHosts()} 留痕；非空 = 考试期间仅允许连接集合内主机（fail-close）。
 */
@Getter
@Setter
@TableName("exam_host")
public class ExamHost {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("exam_id")
    private Long examId;

    @TableField("host_id")
    private Long hostId;
}
