package io.github.kevin.codify.web.dto.req;

import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/**
 * 更新上机题目请求（部分更新，字段均可空）。
 */
@Getter
@Setter
public class ExamQuestionUpdateRequest {

    private String title;
    @Size(max = 256, message = "题目名称不能超过 256 个字符")
    private String name;
    private String referenceAnswer;

    /** V11 新增：题目类型 HANDS_ON / OBJECTIVE */
    private String questionType;

    /** V11 新增：客观题内容 JSON */
    private String objectiveContent;

    private String difficulty;
    private Integer score;
    private Integer suggestedDuration;
    private Boolean isOnline;

    /** 可见范围：PUBLIC / ORGANIZATION / PRIVATE */
    private String visibleScope;

    /** visibleScope=ORGANIZATION 时选择的组织 id 列表 */
    private List<Long> orgIds;

    private Long recommendedGroupId;

    /** 所属章节ID（可空，不关联章节） */
    private Long chapterId;
}
