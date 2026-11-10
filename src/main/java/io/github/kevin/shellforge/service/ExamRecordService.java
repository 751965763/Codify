package io.github.kevin.shellforge.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import io.github.kevin.shellforge.web.dto.ExamRecordDTO;

/**
 * 上机练习记录业务服务接口。
 */
public interface ExamRecordService {

    /**
     * 创建一条 IN_PROGRESS 状态的练习记录（用户进入练习页时调用）。
     *
     * @param questionId        题目 ID
     * @param hostId            练习主机 ID
     * @param userId            用户 ID（由 Controller 从 StpUtil 获取）
     * @param practiceSessionId 关联的练习会话 ID（WS 连接后由后端自动创建，可为空）
     * @return 创建后的记录 DTO
     */
    ExamRecordDTO startExam(Long questionId, Long hostId, Long userId, Long practiceSessionId);

    /**
     * 分页查询练习记录。
     *
     * <p>若当前用户有 {@code exam:record:listAll} 权限则返回全量，
     * 否则仅返回当前用户的记录。
     *
     * @param userId  当前用户 ID（用于权限过滤）
     * @param current 当前页码
     * @param size    每页条数
     * @return 分页结果
     */
    IPage<ExamRecordDTO> page(Long userId, long current, long size);

    /** 查询单条练习记录详情（含关联题目/用户/主机信息）。 */
    ExamRecordDTO getById(Long id);

    // ==================== V11 新增（教师端查询增强 + 改分/重跑） ====================

    /**
     * 教师多维查询练习记录（EXR-01/02）：题目 / 组织 / 学生关键字任意组合；
     * 数据范围按教师所属组织收敛（超管 org_id 为空时不收敛）。
     */
    IPage<ExamRecordDTO> searchTeacher(io.github.kevin.shellforge.web.dto.ExamRecordQuery query);

    /**
     * 记录详情（EXR-03 增强）：记录 + 主机名 + 用户/组织 + 会话信息 + 评分明细。
     */
    ExamRecordDTO detail(Long id);

    /**
     * 教师手动改分（EXR-04，P0）：写 manual_score/adjust_comment + score_adjust_log 留痕，
     * 不覆盖自动评分原始 score（保证重跑永不破坏人工结果）。
     */
    ExamRecordDTO adjustScore(Long recordId, io.github.kevin.shellforge.web.dto.ScoreAdjustRequest request,
                              Long operatorId);

    /**
     * 改分留痕列表（EXR-05 修改历史）。
     */
    java.util.List<io.github.kevin.shellforge.web.dto.ScoreAdjustLogDTO> listAdjustLogs(Long recordId);

    /**
     * 重跑自动评分（EXR-07，P1）：产出建议分写 ai_score，不覆盖 score/manual_score；
     * 无命令来源时抛"无可重放命令"业务异常（前端降级为仅手动改分）。
     */
    io.github.kevin.shellforge.web.dto.GradeResultDTO regrade(Long recordId);

    // ==================== V12 新增：终端会话记录（命令+输出） ====================

    /**
     * 保存终端会话记录（学生交卷前由客户端抓取 xterm buffer 上报）。
     *
     * <p>仅允许记录本人写入（user_id 校验）；重复上传覆盖旧值（以最后一次会话为准）。
     *
     * @param recordId  练习/作答凭证 ID
     * @param userId    当前登录用户 ID
     * @param transcript 终端会话文本（命令+输出），前端已截断至安全长度
     */
    void saveTranscript(Long recordId, Long userId, String transcript);

    /**
     * 读取终端会话记录（教师批阅用）。
     *
     * @return 记录存在时返回 transcript 文本（可能为 null = 学生未上报），记录不存在返回 null
     */
    String getTranscript(Long recordId);

    // ==================== V14 新增：完成练习（学生端提交凭证并结束） ====================

    /** V14 完成练习：提交截图/命令行结果凭证并结束记录（学生端，仅需登录）。 */
    ExamRecordDTO finishPractice(Long recordId, Long userId,
                                  io.github.kevin.shellforge.web.dto.FinishPracticeRequest request);

    // ==================== V16 新增：暂存练习（保存凭证不结束记录） ====================

    /**
     * V16 暂存练习：仅保存凭证（截图/命令行结果），不结束记录，学生可继续练习。
     *
     * <p>凭证校验口径与 {@link #finishPractice} 一致，但允许两者皆空（空 = 清空草稿）；
     * 仅 IN_PROGRESS 状态可暂存，考试作答凭证不支持。
     */
    ExamRecordDTO saveDraft(Long recordId, Long userId,
                            io.github.kevin.shellforge.web.dto.FinishPracticeRequest request);
}
