package io.github.kevin.codify.service;

import io.github.kevin.codify.web.dto.req.GradeRequest;
import io.github.kevin.codify.web.dto.resp.GradeResultDTO;

/**
 * 自动评分业务服务接口。
 *
 * <p>采用命令序列比对策略：解析参考答案 JSON 中的期望命令列表，
 * 与实际练习命令按序比对，计算匹配率 × 题目分值 = 得分。
 *
 * <p>实体级评分复用能力位于 {@code service.internal.ExamGradeServiceInternal}。
 */
public interface ExamGradeService {

    /**
     * 对指定练习记录执行自动评分（完整链路：校验 IN_PROGRESS 状态 + 落库）。
     *
     * @param request 评分请求（含 examRecordId，可携带客户端提取的命令）
     * @return 评分结果
     */
    GradeResultDTO grade(GradeRequest request);
}
