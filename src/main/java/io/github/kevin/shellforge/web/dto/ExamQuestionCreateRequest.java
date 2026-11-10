package io.github.kevin.shellforge.web.dto;

import java.util.List;
import lombok.Getter;
import lombok.Setter;

/**
 * 创建上机题目请求。
 */
@Getter
@Setter
public class ExamQuestionCreateRequest {

    private String title;
    private String name;
    private String referenceAnswer;

    /** V11 新增：题目类型 HANDS_ON=上机操作题（默认）/ OBJECTIVE=客观题 */
    private String questionType;

    /** V11 新增：客观题内容 JSON {stem,options:[{key,text}...],correctKeys:[],objectiveType} */
    private String objectiveContent;

    private String difficulty;
    private Integer score;
    private Integer suggestedDuration;
    private Boolean isOnline;

    /** 可见范围：PUBLIC（所有人）/ ORGANIZATION（指定组织）/ PRIVATE（仅自己） */
    private String visibleScope;

    /** visibleScope=ORGANIZATION 时选择的组织 id 列表 */
    private List<Long> orgIds;

    private Long recommendedGroupId;

    /** 所属章节ID（可空，不关联章节） */
    private Long chapterId;
}
