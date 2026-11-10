package io.github.kevin.shellforge.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/**
 * 上机题目实体，对应数据库表 {@code exam_question}。
 *
 * <p>{@code referenceAnswer} 存储 JSON 格式的参考答案，
 * 当前 version v1，type command-sequence。
 */
@Getter
@Setter
@TableName("exam_question")
public class ExamQuestion {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("title")
    private String title;

    @TableField("name")
    private String name;

    @TableField("reference_answer")
    private String referenceAnswer;

    /** V11 新增：题目类型 HANDS_ON=上机操作题（默认）/ OBJECTIVE=客观题（选择、判断） */
    @TableField("question_type")
    private String questionType;

    /** V11 新增：客观题内容 JSON {stem,options:[{key,text}...],correctKeys:[],objectiveType:SINGLE|MULTI|JUDGE} */
    @TableField("objective_content")
    private String objectiveContent;

    @TableField("difficulty")
    private String difficulty;

    @TableField("score")
    private Integer score;

    @TableField("suggested_duration")
    private Integer suggestedDuration;

    @TableField("is_online")
    private Boolean isOnline;

    /** 可见范围：PUBLIC（所有人可见）/ ORGANIZATION（指定组织可见）/ PRIVATE（仅创建者可见） */
    @TableField("visible_scope")
    private String visibleScope;

    @TableField("recommended_group_id")
    private Long recommendedGroupId;

    /** 所属章节ID（FK→chapter.id），V1.2 新增 */
    @TableField("chapter_id")
    private Long chapterId;

    @TableField("created_by")
    private Long createdBy;

    @TableField("created_at")
    private LocalDateTime createdAt;

    @TableField("updated_at")
    private LocalDateTime updatedAt;
}
