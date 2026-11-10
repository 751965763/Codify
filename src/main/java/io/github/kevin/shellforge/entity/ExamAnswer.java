package io.github.kevin.shellforge.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

/**
 * 学生逐题作答实体（学生 × 考试 × 题目），对应数据库表 {@code exam_answer}。
 *
 * <p>客观题：answerContent 存 {@code {"selectedKeys":["A"]}}，交卷时按
 * objective_content.correctKeys 自动判分写 autoScore；上机题：recordId 关联
 * {@link ExamRecord}（作答凭证），交卷时经自动评分产出建议分，教师批阅覆盖。
 */
@Getter
@Setter
@TableName("exam_answer")
public class ExamAnswer {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("session_id")
    private Long sessionId;

    @TableField("question_ref_id")
    private Long questionRefId;

    /** 冗余自快照：HANDS_ON / OBJECTIVE */
    @TableField("question_type")
    private String questionType;

    /** 客观题作答 JSON：{selectedKeys:["A"]}；上机题为 NULL */
    @TableField("answer_content")
    private String answerContent;

    /** 自动分（客观题判分 / 上机题建议分） */
    @TableField("auto_score")
    private Integer autoScore;

    /** 自动判分明细 JSON */
    @TableField("auto_detail")
    private String autoDetail;

    /** 教师批阅分 */
    @TableField("manual_score")
    private Integer manualScore;

    /** 教师评语 */
    @TableField("manual_comment")
    private String manualComment;

    /** 最终分 = 教师覆盖优先，否则自动分 */
    @TableField("final_score")
    private Integer finalScore;

    /** 状态：UNANSWERED / ANSWERED / GRADED */
    @TableField("status")
    private String status;

    /** 上机题关联的 exam_record.id（作答凭证） */
    @TableField("record_id")
    private Long recordId;

    /** 本题连接过的主机ID数组 JSON（EXA-04 留痕） */
    @TableField("answered_hosts")
    private String answeredHosts;
}
