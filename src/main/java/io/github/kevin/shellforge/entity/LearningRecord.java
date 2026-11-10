package io.github.kevin.shellforge.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/**
 * 学习记录实体（按 用户-卡片 唯一）。
 *
 * <p>{@code status} 以字符串存储（LEARNING / DONE），与 {@link io.github.kevin.shellforge.common.enums.LearningStatus} 对应。
 * 重复学习采用「同一条记录累计叠加、达标即置 DONE、不回退」策略。
 */
@Getter
@Setter
@TableName("learning_record")
public class LearningRecord {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("user_id")
    private Long userId;

    @TableField("card_id")
    private Long cardId;

    @TableField("chapter_id")
    private Long chapterId;

    @TableField("status")
    private String status;

    @TableField("accumulated_duration_sec")
    private Integer accumulatedDurationSec = 0;

    @TableField("required_duration_sec")
    private Integer requiredDurationSec = 15;

    @TableField("started_at")
    private LocalDateTime startedAt;

    @TableField("completed_at")
    private LocalDateTime completedAt;

    @TableField("created_at")
    private LocalDateTime createdAt;

    @TableField("updated_at")
    private LocalDateTime updatedAt;
}
