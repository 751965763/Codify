package io.github.kevin.codify.mapper.projection;

import lombok.Getter;
import lombok.Setter;

/** 学习进度 SQL 聚合投影，仅供 Mapper 与 Service 使用。 */
public final class ChapterProgressProjection {

    private ChapterProgressProjection() {
    }

    /** 单章节卡片计数与 SQL 派生的解锁态。 */
    @Getter
    @Setter
    public static class ChapterProgressRow {
        private Long chapterId;
        private String chapterName;
        private Integer sort;
        private Integer totalCards;
        private Integer doneCards;
        private Boolean unlocked;
    }

    /** 全局卡片计数与 SQL 汇总的章节解锁数。 */
    @Getter
    @Setter
    public static class GlobalProgressRow {
        private Long totalCards;
        private Long doneCards;
        private Integer totalChapters;
        private Integer unlockedChapters;
    }
}
