package io.github.kevin.shellforge.web.vo;

import java.util.List;

import io.github.kevin.shellforge.web.dto.ExamQuestionDTO;
import lombok.Getter;
import lombok.Setter;

/**
 * 上机练习按章节分组视图对象（需求2：章节解锁）。
 *
 * <p>每章包含：章节元信息 + 解锁状态 + 完成进度 + 本章上线题目列表。
 * 未关联章节的题目归入"未分类"组（chapterId=null，恒解锁）。
 */
@Getter
@Setter
public class ExamChapterVO {

    /** 章节ID（null 表示"未分类"组） */
    private Long chapterId;

    /** 章节名称 */
    private String chapterName;

    /** 排序号 */
    private Integer sort;

    /** 当前章是否解锁（第1章恒解锁；第N章解锁⟺第N-1章题目全部已完成） */
    private Boolean unlocked;

    /** 本章上线题目总数 */
    private Integer totalQuestions;

    /** 当前用户已完成题目数（有 GRADED 记录） */
    private Integer completedQuestions;

    /** 本章上线题目列表 */
    private List<ExamQuestionDTO> questions;
}
