package io.github.kevin.shellforge.web.vo;

import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/**
 * 排行榜明细 VO：指定用户的「已评分练习记录」（V13 口径统一）。
 *
 * <p>与排行榜主榜同源（exam_record），得分取
 * {@code COALESCE(manual_score, score)}，保证点开明细后逐条得分之和 == 主榜总分。
 * 旧口径取自 practice_session.score（命令数×时长基础分），与真实评分结果不一致，已废弃。
 */
@Getter
@Setter
public class RankRecordVO {

    /** 练习记录 ID */
    private Long recordId;

    /** 题目要求（exam_question.title） */
    private String questionTitle;

    /** 主机名 */
    private String hostName;

    /** 主机 IP */
    private String hostIp;

    /** 开始时间 */
    private LocalDateTime startTime;

    /** 实际用时（秒） */
    private Integer durationSec;

    /** 自动评分原始分 */
    private Integer score;

    /** 教师改分（NULL=未人工干预） */
    private Integer manualScore;

    /** 展示分 = COALESCE(manual_score, score)，即排行榜计入的分数 */
    private Integer displayScore;

    /** 记录状态 */
    private String status;
}
