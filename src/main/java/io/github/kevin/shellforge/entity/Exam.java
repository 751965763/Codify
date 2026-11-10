package io.github.kevin.shellforge.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/**
 * 上机考试实体，对应数据库表 {@code exam}。
 *
 * <p>一表两用：DRAFT 状态即未发布试卷；PUBLISHED 后学生可见。
 * 时间窗口 + 时长共同决定学生实际作答时间（见 {@link ExamSession#getDeadline()}）。
 */
@Getter
@Setter
@TableName("exam")
public class Exam {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("name")
    private String name;

    @TableField("description")
    private String description;

    @TableField("start_time")
    private LocalDateTime startTime;

    @TableField("end_time")
    private LocalDateTime endTime;

    @TableField("duration_min")
    private Integer durationMin;

    /** 状态：DRAFT（草稿）/ PUBLISHED（已发布）/ WITHDRAWN（已撤回） */
    @TableField("status")
    private String status;

    /** 试卷总分（保存题目时重算） */
    @TableField("total_score")
    private Integer totalScore;

    /** 是否允许考试中重复连接主机（EXM-11 预留） */
    @TableField("allow_reconnect")
    private Boolean allowReconnect;

    @TableField("created_by")
    private Long createdBy;

    @TableField("created_at")
    private LocalDateTime createdAt;

    @TableField("updated_at")
    private LocalDateTime updatedAt;
}
