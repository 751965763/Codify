package io.github.kevin.codify.service;

import io.github.kevin.codify.web.dto.req.ExamAnswerSaveRequest;
import io.github.kevin.codify.web.dto.req.ExamReviewRequest;
import io.github.kevin.codify.web.dto.resp.ExamSessionDTO;
import io.github.kevin.codify.web.vo.ExamResultVO;
import java.util.List;

/**
 * 学生考试作答业务服务接口。
 *
 * <p>覆盖：进入考试（创建/恢复 session，deadline 一次定死）、客观题/上机题作答保存、
 * 交卷（客观题自动判分 + 上机题建议分 + 总分重算）、教师批阅、学生成绩查看。
 */
public interface ExamSessionService {

    /**
     * 进入考试：校验（已发布、时间窗口、组织范围、未交卷），创建或恢复 exam_session
     * （deadline = min(exam.end_time, enter_time + duration_min) 一次定死），
     * 批量生成 exam_answer 行，返回考试详情（题目列表含题型/分值，不含答案）。
     *
     * <p>超时兜底（R3）：若已有 ENTERED 会话但已过 deadline，先置 AUTO_SUBMITTED 再拒绝进入。
     */
    ExamSessionDTO enter(Long examId, Long userId);

    /**
     * 保存客观题作答：{selectedKeys} 存 answer_content，status=ANSWERED。
     */
    void saveObjectiveAnswer(Long sessionId, Long answerId, List<String> selectedKeys, Long userId);

    /**
     * 保存上机题作答凭证：recordId + 主机留痕（追加合并），status=ANSWERED。
     */
    void saveHandsOnAnswer(Long sessionId, Long answerId, Long recordId,
                           List<Long> hostIds, Long userId);

    /**
     * 交卷：①客观题按 correctKeys 自动判分；②上机题对 recordId 对应 exam_record
     * 调 gradeInternal 产出建议分（final_score 先取建议分，教师批阅覆盖）；
     * ③status=SUBMITTED（超时触发为 auto=true → AUTO_SUBMITTED）、重算 total_score；
     * ④重复交卷幂等拒绝（AUTO_SUBMITTED 后重复 submit 幂等返回既有结果）；
     * ⑤P1-3 超时口径：已过 deadline 的手动 submit 按 AUTO_SUBMITTED 计分；
     * ⑥P2-9 竞态占位：条件 UPDATE 抢占提交权，失败者幂等返回。
     */
    ExamSessionDTO submit(Long sessionId, Long userId, boolean auto);

    /** 教师批阅：写 final_score/manual_* + score_adjust_log 留痕；全部题处理完置 DONE。 */
    ExamSessionDTO review(Long sessionId, ExamReviewRequest request, Long operatorId);

    /**
     * 学生查看本人成绩（EXA-09）：review_status=DONE 或考试结束后可见。
     */
    ExamSessionDTO myResult(Long sessionId, Long userId);

    /**
     * 教师端：某场考试的学生成绩列表（EXM-09）。
     *
     * <p>P1-2 数据范围：非超管仅返回本人组织学生的成绩（operatorId 为操作者）。
     */
    List<ExamResultVO> resultsForExam(Long examId, Long operatorId);

    /**
     * 超时兜底（R3）：若 session 处于 ENTERED 且已过 deadline，置 AUTO_SUBMITTED 并触发交卷。
     *
     * @return true = 本次调用执行了自动交卷
     */
    /** 校验考试终端的会话、题目与主机绑定，失败时拒绝。 */
    void validateTerminalAccess(Long sessionId, Long answerId, Long hostId, Long userId);

    boolean autoSubmitIfExpired(Long sessionId);
}
