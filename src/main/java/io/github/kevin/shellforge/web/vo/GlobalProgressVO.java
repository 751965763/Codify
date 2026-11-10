package io.github.kevin.shellforge.web.vo;

import lombok.Getter;
import lombok.Setter;

/** 全局学习进度 VO（按卡片数统计）。 */
@Getter
@Setter
public class GlobalProgressVO {

    /** 已启用卡片总数 */
    private Integer totalCards;

    /** 已学完卡片数（当前用户） */
    private Integer doneCards;

    /** 完成百分比，round(done/total*100) */
    private Integer percent;

    /** 章节总数（已启用） */
    private Integer totalChapters;

    /** 已解锁章节数（当前用户） */
    private Integer unlockedChapters;
}
