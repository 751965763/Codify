package io.github.kevin.codify.web.dto.resp;

import java.time.LocalDateTime;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/**
 * 学习卡片数据传输对象。
 *
 * <p>{@code knowledgePointIds} / {@code knowledgePointNames} 为关联知识点，便于列表与详情展示。
 */
@Getter
@Setter
public class LearningCardDTO {

    private Long id;
    private String title;
    private String content;
    private String difficulty;
    private String tags;

    /** 背景色（CSS 渐变字符串） */
    private String bgColor;

    private Integer status;
    private Long createdBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /** 所属章节 ID（可空：未分配章节的卡片不计入章节进度，仍计入全局进度） */
    private Long chapterId;

    /** 所属章节名称 */
    private String chapterName;

    /** 要求学习时长（秒），创建/编辑时服务端校验 >= 15 */
    private Integer requiredDurationSec;

    /** 当前登录用户对该卡片的学习状态（LEARNING / DONE，未开始为 null） */
    private String learningStatus;

    /** 当前登录用户对该卡片的累计学习时长（秒） */
    private Integer accumulatedDurationSec;

    /** 关联知识点 id 列表 */
    private List<Long> knowledgePointIds;

    /** 关联知识点名称列表（展示用） */
    private List<String> knowledgePointNames;
}
