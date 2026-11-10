package io.github.kevin.shellforge.service;

import io.github.kevin.shellforge.entity.ExamRecord;
import io.github.kevin.shellforge.entity.PracticeCommand;
import io.github.kevin.shellforge.web.dto.GradeRequest;
import io.github.kevin.shellforge.web.dto.GradeResultDTO;
import java.util.List;

/**
 * 自动评分业务服务接口。
 *
 * <p>采用命令序列比对策略：解析参考答案 JSON 中的期望命令列表，
 * 与实际练习命令按序比对，计算匹配率 × 题目分值 = 得分。
 *
 * <p>V11 新增 {@link #gradeInternal(ExamRecord, List)}：纯比对（不落库、不校验状态），
 * 供练习记录重跑评分（建议分写 ai_score，不覆盖教师分）与考试交卷建议分复用。
 */
public interface ExamGradeService {

    /**
     * 对指定练习记录执行自动评分（完整链路：校验 IN_PROGRESS 状态 + 落库）。
     *
     * @param request 评分请求（含 examRecordId，可携带客户端提取的命令）
     * @return 评分结果
     */
    GradeResultDTO grade(GradeRequest request);

    /**
     * 纯函数式评分（V11 新增）：只做「参考答案解析 + 命令比对 + 得分计算」，
     * <b>不</b>校验记录状态、<b>不</b>写库。调用方自行决定结果落库位置
     * （练习重跑 → ai_score；考试交卷 → exam_answer.auto_score）。
     *
     * @param record         练习记录（须含 questionId）
     * @param actualCommands 实际执行命令列表（按执行顺序）
     * @return 评分结果（score = round(匹配率 × 题目分值)，含明细）
     */
    GradeResultDTO gradeInternal(ExamRecord record, List<PracticeCommand> actualCommands);

    /**
     * 加载一条练习记录可用的实际命令来源（V11 新增，供重跑评分使用）：
     * 优先 practice_command 表（按 practice_session_id，兼容旧数据回退解析），
     * 新客户端模式下命令不落库 → 返回空列表（调用方报"无可重放命令"）。
     */
    List<PracticeCommand> loadActualCommandsForRecord(ExamRecord record);
}
