package io.github.kevin.shellforge.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/**
 * 学生考试作答主记录实体（学生 × 考试），对应数据库表 {@code exam_session}。
 *
 * <p>计时口径：{@code deadline = min(exam.end_time, enter_time + duration_min)}，
 * 进入时一次定死，前后端均以 deadline 为准。
 */
@Getter
@Setter
@TableName("exam_session")
public class ExamSession {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("exam_id")
    private Long examId;

    @TableField("user_id")
    private Long userId;

    /** 首次进入时间（计时起点） */
    @TableField("enter_time")
    private LocalDateTime enterTime;

    /** 作答截止 = min(exam.end_time, enter_time + duration_min) */
    @TableField("deadline")
    private LocalDateTime deadline;

    @TableField("submit_time")
    private LocalDateTime submitTime;

    /** 实际用时（秒） */
    @TableField("duration_sec")
    private Integer durationSec;

    /** 状态：ENTERED（进行中）/ SUBMITTED（已交卷）/ AUTO_SUBMITTED（超时自动交卷） */
    @TableField("status")
    private String status;

    /** 总分 = 各 exam_answer.final_score 之和（交卷/批阅后重算） */
    @TableField("total_score")
    private Integer totalScore;

    /** 批阅状态：PENDING（待批阅）/ DONE（已批阅） */
    @TableField("review_status")
    private String reviewStatus;

    @TableField("review_comment")
    private String reviewComment;

    @TableField("reviewed_by")
    private Long reviewedBy;

    @TableField("reviewed_at")
    private LocalDateTime reviewedAt;
}
