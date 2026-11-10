package io.github.kevin.shellforge.service;

import io.github.kevin.shellforge.web.dto.AiGradeResultDTO;

/**
 * AI 评分业务服务接口（V7 新增）。
 *
 * <p>通过大模型 API 对练习记录进行智能评分。评分流程：
 * <ol>
 *   <li>查询 ExamRecord → 获取 questionId、practiceSessionId</li>
 *   <li>查询 ExamQuestion → 获取 title、referenceAnswer</li>
 *   <li>查询 PracticeCommand 列表（按 seq 排序）→ 拼接命令序列文本</li>
 *   <li>从 sys_ai_config 获取 AI 配置（baseUrl、apiKey、modelName）</li>
 *   <li>构建 OpenAI 兼容请求体 → RestTemplate POST 调用大模型 API</li>
 *   <li>解析 JSON 响应 → 更新 exam_record.ai_score / ai_score_detail</li>
 *   <li>返回 AiGradeResultDTO</li>
 * </ol>
 *
 * <p>异常处理：AI 评分失败时不抛异常，返回 score=0 + comment="AI 评分失败: {error}"。
 */
public interface AiGradeService {

    /**
     * 对指定练习记录执行 AI 评分。
     *
     * @param examRecordId 练习记录 ID
     * @return AI 评分结果
     */
    AiGradeResultDTO gradeByAI(Long examRecordId);
}
