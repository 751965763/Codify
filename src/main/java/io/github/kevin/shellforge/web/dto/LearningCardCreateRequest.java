package io.github.kevin.shellforge.web.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/**
 * 创建学习卡片请求体。knowledgePointIds 为关联知识点 id 列表（可空）。
 */
@Getter
@Setter
public class LearningCardCreateRequest {

    @NotBlank(message = "标题不能为空")
    private String title;

    @NotBlank(message = "内容不能为空")
    private String content;

    @NotBlank(message = "难度不能为空")
    private String difficulty;

    /** 标签（逗号分隔字符串，由前端组织后传入；可空） */
    private String tags;

    /** 背景色（CSS 渐变字符串，可空） */
    private String bgColor;

    /** 所属章节 ID（可空） */
    private Long chapterId;

    /** 要求学习时长（秒），服务端校验 >= 180（3 分钟） */
    @NotNull(message = "要求学习时长不能为空")
    @Min(value = 180, message = "要求学习时长需 >= 180 秒（3 分钟）")
    private Integer requiredDurationSec;

    /** 关联知识点 id 列表 */
    private List<Long> knowledgePointIds = List.of();
}
