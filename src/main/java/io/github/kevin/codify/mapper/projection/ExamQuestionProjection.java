package io.github.kevin.codify.mapper.projection;

import java.time.LocalDateTime;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/** 题目查询内部投影；不得出现在 Service 公共签名或 Web 层。 */
public final class ExamQuestionProjection {

    private ExamQuestionProjection() {
    }

    /** 题目行：章节名由 JOIN 回填，组织 ID 由当前结果集批量补充。 */
    @Getter
    @Setter
    public static class QuestionRow {
        private Long id;
        private String title;
        private String name;
        private String referenceAnswer;
        private String questionType;
        private String objectiveContent;
        private String difficulty;
        private Integer score;
        private Integer suggestedDuration;
        private Boolean isOnline;
        private String visibleScope;
        private Long recommendedGroupId;
        private Long chapterId;
        private String chapterName;
        private Long createdBy;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;
        private Boolean visible;
    }

    /** 当前结果集内题目的组织关联，用于一次批量 enrichment。 */
    @Getter
    @Setter
    public static class OrgRow {
        private Long questionId;
        private Long orgId;
    }

    /** SQL 已聚合计数、派生解锁并完成启用/未分类分组的章节行。 */
    @Getter
    @Setter
    public static class ChapterRow {
        private String groupKey;
        private Long chapterId;
        private String chapterName;
        private Integer sort;
        private Integer totalQuestions;
        private Integer completedQuestions;
        private Boolean unlocked;
        private List<QuestionRow> questions;
    }
}
