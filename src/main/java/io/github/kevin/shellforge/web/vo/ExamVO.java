package io.github.kevin.shellforge.web.vo;

import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/**
 * 学生考试列表 VO（EXA-01：我的考试）。
 *
 * <p>状态机（服务器时间计算）：NOT_STARTED 未开始 / IN_PROGRESS 进行中 / ENDED 已结束；
 * 附本人 session 摘要（未进入 / 进行中 / 已交卷）与已批阅成绩。
 */
@Getter
@Setter
public class ExamVO {

    private Long id;
    private String name;
    private String description;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private Integer durationMin;
    /** NOT_STARTED / IN_PROGRESS / ENDED */
    private String examStatus;
    /** 试卷总分 */
    private Integer totalScore;

    // ---- 本人 session 摘要（未进入时为 null）----
    /** 本人 exam_session.id */
    private Long mySessionId;
    /** ENTERED（进行中）/ SUBMITTED / AUTO_SUBMITTED（已交卷） */
    private String mySessionStatus;
    /** 本人总分（已交卷后） */
    private Integer myTotalScore;
    /** PENDING / DONE（EXA-09 成绩查看入口） */
    private String myReviewStatus;
}
