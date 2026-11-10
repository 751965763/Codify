package io.github.kevin.shellforge.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/**
 * 改分留痕实体，对应数据库表 {@code score_adjust_log}。
 *
 * <p>练习记录改分（EXAM_RECORD）与考试批阅改分（EXAM_ANSWER）共用，
 * append-only，保证成绩可追溯。
 */
@Getter
@Setter
@TableName("score_adjust_log")
public class ScoreAdjustLog {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 目标类型：EXAM_RECORD / EXAM_ANSWER */
    @TableField("target_type")
    private String targetType;

    @TableField("target_id")
    private Long targetId;

    @TableField("old_score")
    private Integer oldScore;

    @TableField("new_score")
    private Integer newScore;

    @TableField("comment")
    private String comment;

    @TableField("operator_id")
    private Long operatorId;

    @TableField("created_at")
    private LocalDateTime createdAt;
}
