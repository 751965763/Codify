package io.github.kevin.codify.web.vo;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 统计维度下的单个分组项（上机统计页通用）。
 *
 * <p>{@code id} 统一用字符串承载：组织/章节分组为数字 ID 的文本形式（{@code "0"} 表示
 * 未分组/未分章），状态分组为英文枚举值（如 {@code SUBMITTED}）。前端下钻时把
 * {@code id} 原样回传给 {@code /api/exam-statistics/detail} 即可。
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class StatItemVO {

    /** 分组 ID：组织/章节为数字字符串，状态为英文枚举值 */
    private String id;

    /** 分组展示名（组织名 / 章节名 / 状态中文名） */
    private String name;

    /** 该分组下的上机会话记录数 */
    private Long count;
}
