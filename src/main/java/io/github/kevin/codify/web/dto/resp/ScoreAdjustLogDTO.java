package io.github.kevin.codify.web.dto.resp;

import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/**
 * 改分留痕 DTO（EXR-05 修改历史）。
 */
@Getter
@Setter
public class ScoreAdjustLogDTO {

    private Long id;
    /** EXAM_RECORD / EXAM_ANSWER */
    private String targetType;
    private Long targetId;
    private Integer oldScore;
    private Integer newScore;
    private String comment;
    private Long operatorId;
    /** 回填：操作人用户名 */
    private String operatorName;
    private LocalDateTime createdAt;
}
