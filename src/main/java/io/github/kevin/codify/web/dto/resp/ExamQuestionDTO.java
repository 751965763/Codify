package io.github.kevin.codify.web.dto.resp;

import java.time.LocalDateTime;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/**
 * 上机题目数据传输对象，用于列表与详情展示。
 */
@Getter
@Setter
public class ExamQuestionDTO {

    private Long id;
    private String title;
    private String name;
    private String referenceAnswer;
    /** V11 新增：题目类型 HANDS_ON / OBJECTIVE */
    private String questionType;
    /** V11 新增：客观题内容 JSON（含 correctKeys，仅教师端使用） */
    private String objectiveContent;
    private String difficulty;
    private Integer score;
    private Integer suggestedDuration;
    private Boolean isOnline;
    private String visibleScope;
    private List<java.lang.Long> orgIds;
    private Long recommendedGroupId;
    /** 所属章节ID */
    private Long chapterId;
    /** 所属章节名称（联表回填） */
    private String chapterName;
    private Long createdBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
