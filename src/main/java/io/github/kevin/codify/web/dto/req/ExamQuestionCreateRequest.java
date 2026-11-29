package io.github.kevin.codify.web.dto.req;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/**
 * 创建上机题目请求。
 */
@Getter
@Setter
public class ExamQuestionCreateRequest {

    @NotBlank(message = "题目要求不能为空")
    private String title;
    @NotBlank(message = "题目名称不能为空")
    @Size(max = 256, message = "题目名称不能超过 256 个字符")
    private String name;
    private String referenceAnswer;

    /** V11 新增：题目类型 HANDS_ON=上机操作题（默认）/ OBJECTIVE=客观题 */
    private String questionType;

    /** V11 新增：客观题内容 JSON {stem,options:[{key,text}...],correctKeys:[],objectiveType} */
    private String objectiveContent;

    @NotBlank(message = "难易程度不能为空")
    @Size(max = 16, message = "难易程度不能超过 16 个字符")
    private String difficulty;
    @NotNull(message = "分值不能为空")
    @Min(value = 1, message = "分值不能小于 1")
    @Max(value = 100, message = "分值不能大于 100")
    private Integer score;
    @Min(value = 1, message = "建议练习时长不能小于 1")
    private Integer suggestedDuration;
    private Boolean isOnline;

    @Pattern(regexp = "PUBLIC|ORGANIZATION|PRIVATE", message = "可见范围取值无效")
    private String visibleScope;

    /** visibleScope=ORGANIZATION 时选择的组织 id 列表 */
    private List<Long> orgIds;

    private Long recommendedGroupId;

    /** 所属章节ID（可空，不关联章节） */
    private Long chapterId;
}
