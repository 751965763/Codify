package io.github.kevin.codify.service;

import io.github.kevin.codify.common.PageResult;
import io.github.kevin.codify.web.dto.resp.ExamRecordDTO;
import io.github.kevin.codify.web.vo.ExamStatisticsVO;

/**
 * 上机统计聚合服务：按组织 / 章节 / 状态统计会话数，并支持下钻查看明细记录。
 *
 * <p>统计对象与下钻明细口径一致：仅 {@code exam_record.exam_answer_id IS NULL} 的练习记录，
 * 且按当前登录用户身份收敛数据范围（超管全部；教师本人组织；学生仅本人）。
 */
public interface ExamStatisticsService {

    /** 三维度聚合统计（组织 / 章节 / 状态）及总数。 */
    ExamStatisticsVO stats();

    /**
     * 按维度下钻查看明细会话记录。
     *
     * @param dimension 维度：{@code org} / {@code chapter} / {@code status}（大小写不敏感）
     * @param id        分组 ID：org/chapter 为数字字符串（{@code "0"} 表示未分组/未分章）；
     *                  status 为英文枚举值（如 {@code SUBMITTED}），也兼容中文展示名
     * @param current   当前页码
     * @param size      每页条数
     */
    PageResult<ExamRecordDTO> detail(String dimension, String id, long current, long size);

    /**
     * 兼容以数字 ID 下钻的调用形式（org/chapter 维度）。
     *
     * <p>status 维度请使用 {@link #detail(String, String, long, long)} 传英文枚举值。
     */
    default PageResult<ExamRecordDTO> detail(String dimension, Long id, long current, long size) {
        return detail(dimension, id == null ? null : String.valueOf(id), current, size);
    }
}
