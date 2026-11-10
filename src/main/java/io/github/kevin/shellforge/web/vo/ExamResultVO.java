package io.github.kevin.shellforge.web.vo;

import java.util.List;
import lombok.Getter;
import lombok.Setter;

/**
 * 考试成绩 VO（教师端成绩列表 EXM-09）。
 */
@Getter
@Setter
public class ExamResultVO {

    /** 考试作答主记录 ID */
    private Long sessionId;
    private Long userId;
    private String username;
    /** 用户昵称（真实姓名） */
    private String realName;
    /** 所属组织名称 */
    private String orgName;
    /** ENTERED / SUBMITTED / AUTO_SUBMITTED */
    private String sessionStatus;
    /** 实际用时（秒） */
    private Integer durationSec;
    /** 总分 */
    private Integer totalScore;
    /** PENDING / DONE */
    private String reviewStatus;

    /** 逐题得分（按卷面顺序） */
    private List<AnswerScoreVO> answers;

    /**
     * 单题得分 VO。
     */
    @Getter
    @Setter
    public static class AnswerScoreVO {

        private Long answerId;
        private Long questionRefId;
        private String questionName;
        /** HANDS_ON / OBJECTIVE */
        private String questionType;
        /** 本题分值（满分） */
        private Integer score;
        /** 自动分（客观题判分 / 上机题建议分） */
        private Integer autoScore;
        /** 教师批阅分 */
        private Integer manualScore;
        /** 最终分 */
        private Integer finalScore;
        /** 客观题作答 JSON（批阅端展示作答内容） */
        private String answerContent;
        /** 上机题自动评分明细 JSON（批阅端展示建议分明细） */
        private String autoDetail;
        /** V12 新增：作答凭证 ID（exam_record.id，上机题批阅时据此拉取终端会话记录） */
        private Long recordId;
    }
}
