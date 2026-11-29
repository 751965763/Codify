package io.github.kevin.codify.web.vo;

import java.util.List;
import lombok.Getter;
import lombok.Setter;

/**
 * 上机统计聚合视图对象：按组织 / 章节 / 状态三个维度分组计数，支持点击下钻。
 *
 * <p>统计口径：以 {@code exam_record} 为准的练习会话记录，且强制过滤
 * {@code exam_answer_id IS NULL}（排除考试作答凭证）。
 */
@Getter
@Setter
public class ExamStatisticsVO {

    /** 当前数据范围内的会话总数（等于各状态分组计数之和） */
    private Long totalSessions;

    /** 按组织分组（user.org_id → organization.name，无组织归入 id=0「未分组」） */
    private List<StatItemVO> byOrg;

    /** 按章节分组（exam_question.chapter_id → chapter.name，未分章归入 id=0「未分章」） */
    private List<StatItemVO> byChapter;

    /** 按状态分组（id=英文枚举、name=中文名） */
    private List<StatItemVO> byStatus;
}
