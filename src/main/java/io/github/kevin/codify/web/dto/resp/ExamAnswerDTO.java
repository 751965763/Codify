package io.github.kevin.codify.web.dto.resp;

import java.util.List;
import lombok.Getter;
import lombok.Setter;

/**
 * 逐题作答 DTO。
 *
 * <p>学生端/批阅端共用。客观题只回填 stem + options（不含 correctKeys，防泄漏）；
 * 上机题回填 recordId 与连接主机留痕。
 */
@Getter
@Setter
public class ExamAnswerDTO {

    private Long id;
    private Long sessionId;
    private Long questionRefId;
    /** 回填：题库题目 ID */
    private Long questionId;
    /** 回填：题目名称 */
    private String questionName;
    /** 回填：题目要求 */
    private String questionTitle;
    /** HANDS_ON / OBJECTIVE */
    private String questionType;
    /** 本题分值（来自卷面） */
    private Integer score;

    // ---- 客观题（不回填正确答案）----
    /** 客观题题干 */
    private String objectiveStem;
    /** 客观题选项 [{key:"A", text:"..."}] */
    private List<ObjectiveOption> objectiveOptions;
    /** 学生作答 JSON：{selectedKeys:["A"]}（原样透出） */
    private String answerContent;

    /** 自动分（客观题判分 / 上机题建议分） */
    private Integer autoScore;
    /** 自动判分明细 JSON */
    private String autoDetail;
    /** 教师批阅分 */
    private Integer manualScore;
    /** 教师评语 */
    private String manualComment;
    /** 最终分 = 教师覆盖优先，否则自动分 */
    private Integer finalScore;
    /** UNANSWERED / ANSWERED / GRADED */
    private String status;
    /** 上机题关联的 exam_record.id（作答凭证） */
    private Long recordId;
    /** 本题连接过的主机 ID 集合（留痕） */
    private List<Long> answeredHosts;

    /**
     * 客观题选项（不含正确答案标记）。
     */
    @Getter
    @Setter
    public static class ObjectiveOption {

        private String key;
        private String text;
    }
}
