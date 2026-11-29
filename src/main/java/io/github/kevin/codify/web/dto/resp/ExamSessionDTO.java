package io.github.kevin.codify.web.dto.resp;

import io.github.kevin.codify.web.dto.resp.ExamAnswerDTO;

import java.time.LocalDateTime;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/**
 * 考试作答主记录（学生 × 考试）DTO。
 *
 * <p>学生进入考试 / 恢复作答 / 查看成绩共用；answers 按 sortNo 升序，
 * 不含参考答案与客观题正确答案（防泄漏）。
 */
@Getter
@Setter
public class ExamSessionDTO {

    private Long id;
    private Long examId;
    /** 回填：考试名称 */
    private String examName;
    /** 回填：试卷总分 */
    private Integer examTotalScore;
    private Long userId;
    private LocalDateTime enterTime;
    /** 作答截止时间（倒计时终点） */
    private LocalDateTime deadline;
    private LocalDateTime submitTime;
    /** 实际用时（秒） */
    private Integer durationSec;
    /** ENTERED / SUBMITTED / AUTO_SUBMITTED */
    private String status;
    /** 总分 = Σ final_score */
    private Integer totalScore;
    /** PENDING / DONE */
    private String reviewStatus;
    /** 总评语 */
    private String reviewComment;

    /** 逐题作答（按卷面顺序） */
    private List<ExamAnswerDTO> answers;
}
