package io.github.kevin.shellforge.web.dto;

import jakarta.validation.constraints.Min;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/**
 * 更新学习卡片请求体（部分更新，所有字段均可为空）。knowledgePointIds 为空表示清空关联。
 */
@Getter
@Setter
public class LearningCardUpdateRequest {

    private String title;

    private String content;

    private String difficulty;

    private String tags;

    /** 背景色（CSS 渐变字符串，传 null 表示不修改） */
    private String bgColor;

    /** 所属章节 ID（可空；传 null 表示不修改） */
    private Long chapterId;

    /**
     * 要求学习时长（秒）。
     *
     * <p>编辑为管理动作而非学习动作，不强制 3 分钟下限（否则存量卡片 required=15/20 无法保存）；
     * 仅防 0/负数。实际学习的 180 秒下限由 LearningRecordServiceImpl 在学习时统一执行。
     */
    @Min(value = 1, message = "要求学习时长需为正整数")
    private Integer requiredDurationSec;

    /** 关联知识点 id 列表（传 null 表示不修改关联；传空列表表示清空） */
    private List<Long> knowledgePointIds;
}
