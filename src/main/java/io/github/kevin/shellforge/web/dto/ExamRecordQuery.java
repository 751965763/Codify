package io.github.kevin.shellforge.web.dto;

import lombok.Getter;
import lombok.Setter;

/**
 * 教师视角练习记录多维查询请求：GET /api/exam-records/search。
 *
 * <p>三条件任意组合：题目 / 组织 / 学生关键字（姓名/学号模糊）；
 * 数据范围按教师所属组织收敛（超管 org_id 为空时不收敛）。
 */
@Getter
@Setter
public class ExamRecordQuery {

    /** 按题目过滤（EXR-02 按题目下钻） */
    private Long questionId;

    /** 按组织过滤（扁平单级，精确匹配 user.org_id；为空时默认教师本组织） */
    private Long orgId;

    /** 学生关键字（username / nickname 模糊） */
    private String userKeyword;

    private long current = 1;

    private long size = 20;
}
