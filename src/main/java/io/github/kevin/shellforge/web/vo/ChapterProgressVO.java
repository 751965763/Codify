package io.github.kevin.shellforge.web.vo;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;
import lombok.Setter;

/** 单章节学习进度 VO（含派生解锁态）。 */
@Getter
@Setter
public class ChapterProgressVO {

    private Long chapterId;
    private String chapterName;
    private Integer sort;
    private Integer totalCards;
    private Integer doneCards;
    private Integer percent;

    /** 派生解锁态（读取时计算，不落库）。JSON 字段名保持 isUnlocked 以匹配前端。 */
    @JsonProperty("isUnlocked")
    private Boolean unlocked;
}
