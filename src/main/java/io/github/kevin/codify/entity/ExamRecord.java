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
 * 上机练习记录实体，对应数据库表 {@code exam_record}。
 *
 * <p>通过 {@code practiceSessionId} 关联 {@link PracticeSession}，
 * 评分时查询 {@code practice_command} 进行命令序列比对。
 *
 * <p>V7 新增 {@code aiScore} / {@code aiScoreDetail} 字段，
 * 与原有 {@code score} / {@code scoreDetail} 独立，AI 评分作为辅助参考。
 */
@Getter
@Setter
@TableName("exam_record")
public class ExamRecord implements HasAudit {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("question_id")
    private Long questionId;

    @TableField("user_id")
    private Long userId;

    @TableField("host_id")
    private Long hostId;

    @TableField("practice_session_id")
    private Long practiceSessionId;

    /** V17 新增：代码练习所在的编程工作台工作区ID（SSH 练习为 NULL） */
    @TableField("workspace_id")
    private Long workspaceId;

    /** V17 新增：提交代码时生成的快照ID（code_snapshot.id），查看即回放该快照 */
    @TableField("snapshot_id")
    private Long snapshotId;

    @TableField("start_time")
    private LocalDateTime startTime;

    @TableField("end_time")
    private LocalDateTime endTime;

    @TableField("duration_sec")
    private Integer durationSec;

    @TableField("score")
    private Integer score;

    /** V11 新增：教师改分后的最终得分（NULL=未人工干预，展示用 COALESCE(manual_score, score)） */
    @TableField("manual_score")
    private Integer manualScore;

    /** V11 新增：最近一次改分批注 */
    @TableField("adjust_comment")
    private String adjustComment;

    /** V11 新增：考试作答行ID（exam_answer.id，非考试练习为 NULL） */
    @TableField("exam_answer_id")
    private Long examAnswerId;

    @TableField("score_detail")
    private String scoreDetail;

    /** V7 新增：AI 评分得分（NULL = 未进行 AI 评分） */
    @TableField("ai_score")
    private Integer aiScore;

    /** V7 新增：AI 评分明细（JSON: {score, maxScore, comment, deductions}） */
    @TableField("ai_score_detail")
    private String aiScoreDetail;

    /**
     * V12 新增：终端会话记录（学生作答时的命令输入与运行输出快照，交卷时由客户端抓取 xterm buffer 上报）。
     * {@code select = false}：列表/详情默认不查大字段，仅经专门的 transcript 查询显式读取。
     */
    @TableField(value = "transcript", select = false)
    private String transcript;

    /** V14 新增：完成练习时提交的截图 URL（多个用逗号分隔），select=false 避免列表默认查大字段 */
    @TableField(value = "submit_screenshot", select = false)
    private String submitScreenshot;

    /** V14 新增：完成练习时提交的命令行结果（终端会话全文，可编辑） */
    @TableField(value = "submit_output", select = false)
    private String submitOutput;

    /** V14 新增：完成练习时间 */
    @TableField("finish_time")
    private LocalDateTime finishTime;

    /** V17 新增：学生撤回时间（status=REVOKED 时有值） */
    @TableField("revoke_time")
    private LocalDateTime revokeTime;

    /** 状态：IN_PROGRESS / SUBMITTED / GRADED / ABANDONED / REVOKED（学生撤回，教师不可见） */
    @TableField("status")
    private String status;

    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(value = "updated_at", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
