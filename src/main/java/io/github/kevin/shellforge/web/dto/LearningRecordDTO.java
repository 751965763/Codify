package io.github.kevin.shellforge.web.dto;

import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/** 学习记录对外 DTO。 */
@Getter
@Setter
public class LearningRecordDTO {

    private Long id;
    private Long cardId;
    private Long chapterId;
    private String status;
    private Integer accumulatedDurationSec;
    private Integer requiredDurationSec;
    private LocalDateTime startedAt;
    private LocalDateTime completedAt;
}
