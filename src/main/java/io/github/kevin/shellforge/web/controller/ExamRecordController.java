package io.github.kevin.shellforge.web.controller;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.metadata.IPage;
import io.github.kevin.shellforge.common.R;
import io.github.kevin.shellforge.common.annotation.OperationLog;
import io.github.kevin.shellforge.common.enums.OperTypeEnum;
import io.github.kevin.shellforge.service.ExamRecordService;
import io.github.kevin.shellforge.web.dto.ExamRecordDTO;
import io.github.kevin.shellforge.web.dto.ExamRecordQuery;
import io.github.kevin.shellforge.web.dto.FinishPracticeRequest;
import io.github.kevin.shellforge.web.dto.GradeResultDTO;
import io.github.kevin.shellforge.web.dto.ScoreAdjustLogDTO;
import io.github.kevin.shellforge.web.dto.ScoreAdjustRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 上机练习记录 REST 控制器（V5 新增；V11 增加教师多维查询/改分/留痕/重跑端点）。
 */
@RestController
@RequestMapping("/api/exam-records")
@RequiredArgsConstructor
public class ExamRecordController {

    private final ExamRecordService examRecordService;

    /**
     * 创建练习记录（用户进入练习页时调用）。
     *
     * <p>入参 {@code {questionId, hostId, practiceSessionId}}，
     * userId 从当前登录会话获取。
     */
    @SaCheckPermission("exam:practice")
    @PostMapping("/start")
    public R<ExamRecordDTO> start(@RequestBody Map<String, Long> body) {
        Long questionId = body.get("questionId");
        Long hostId = body.get("hostId");
        Long practiceSessionId = body.get("practiceSessionId");
        Long userId = StpUtil.getLoginIdAsLong();
        return R.ok(examRecordService.startExam(questionId, hostId, userId, practiceSessionId));
    }

    @SaCheckPermission("exam:record:list")
    @GetMapping
    public R<IPage<ExamRecordDTO>> page(
            @RequestParam(defaultValue = "1") long current,
            @RequestParam(defaultValue = "20") long size) {
        Long userId = StpUtil.getLoginIdAsLong();
        return R.ok(examRecordService.page(userId, current, size));
    }

    @SaCheckPermission("exam:record:list")
    @GetMapping("/{id}")
    public R<ExamRecordDTO> get(@PathVariable Long id) {
        return R.ok(examRecordService.getById(id));
    }

    // ==================== V11 新增：教师端查询增强 + 改分 / 重跑 ====================

    /**
     * 教师多维查询（EXR-01/02）：题目 / 组织 / 学生关键字任意组合；
     * 数据范围按教师所属组织收敛（超管不收敛）。学生端现有 {@code GET /api/exam-records} 不变。
     */
    @SaCheckPermission("exam:record:list")
    @GetMapping("/search")
    public R<IPage<ExamRecordDTO>> search(ExamRecordQuery query) {
        return R.ok(examRecordService.searchTeacher(query));
    }

    /** EXR-03 记录详情增强：记录 + 主机名 + 用户/组织 + 会话信息 + 评分明细。 */
    @SaCheckPermission("exam:record:list")
    @GetMapping("/{id}/detail")
    public R<ExamRecordDTO> detail(@PathVariable Long id) {
        return R.ok(examRecordService.detail(id));
    }

    /** EXR-04 教师手动改分（P0）：写 manual_score/adjust_comment + score_adjust_log 留痕。 */
    @SaCheckPermission("exam:record:adjust")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "练习记录改分", menuName = "练习记录")
    @PostMapping("/{id}/adjust-score")
    public R<ExamRecordDTO> adjustScore(
            @PathVariable Long id, @Valid @RequestBody ScoreAdjustRequest request) {
        Long operatorId = StpUtil.getLoginIdAsLong();
        return R.ok(examRecordService.adjustScore(id, request, operatorId));
    }

    /** EXR-05 改分留痕列表（修改历史）。 */
    @SaCheckPermission("exam:record:list")
    @GetMapping("/{id}/adjust-logs")
    public R<List<ScoreAdjustLogDTO>> adjustLogs(@PathVariable Long id) {
        return R.ok(examRecordService.listAdjustLogs(id));
    }

    /** EXR-07 重跑自动评分（P1）：建议分写 ai_score，不覆盖 score/manual_score。 */
    @SaCheckPermission("exam:grade")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "重跑自动评分", menuName = "练习记录")
    @PostMapping("/{id}/regrade")
    public R<GradeResultDTO> regrade(@PathVariable Long id) {
        return R.ok(examRecordService.regrade(id));
    }

    // ==================== V12 新增：终端会话记录（命令+输出） ====================

    /**
     * 保存终端会话记录（V12）：学生交卷前由前端抓取 xterm buffer（含命令与输出）上报。
     *
     * <p>仅登录即可（学生端范式，与 {@code /start} 的 exam:practice 不同——
     * 学生角色已持有 exam:practice，此处用 @SaCheckLogin 保持一致口径）；
     * 服务端校验 record 归属当前用户。
     */
    @SaCheckLogin
    @PutMapping("/{id}/transcript")
    public R<Void> saveTranscript(@PathVariable Long id, @RequestBody Map<String, String> body) {
        Long userId = StpUtil.getLoginIdAsLong();
        examRecordService.saveTranscript(id, userId, body.get("transcript"));
        return R.ok();
    }

    /** 读取终端会话记录（V12，教师批阅）：返回 {@code {transcript}}，未上报时为空串。 */
    @SaCheckPermission("exam:paper:review")
    @GetMapping("/{id}/transcript")
    public R<Map<String, String>> getTranscript(@PathVariable Long id) {
        String transcript = examRecordService.getTranscript(id);
        return R.ok(Map.of("transcript", transcript != null ? transcript : ""));
    }

    // ==================== V14 新增：完成练习（学生端提交凭证并结束） ====================

    /**
     * 完成练习：学生提交截图 URL 列表 / 命令行结果（至少一类），服务端结束记录。
     * 仅要求登录——学生角色没有 exam:grade，不能复用 /api/exam-grade/submit 的权限口径。
     */
    @SaCheckLogin
    @PostMapping("/{id}/finish")
    public R<ExamRecordDTO> finish(@PathVariable Long id,
                                   @RequestBody FinishPracticeRequest request) {
        return R.ok(examRecordService.finishPractice(id, StpUtil.getLoginIdAsLong(), request));
    }

    // ==================== V16 新增：暂存练习（保存凭证不结束记录） ====================

    /** V16 暂存练习：仅保存凭证（截图/命令行结果），不结束记录，可继续练习。 */
    @SaCheckLogin
    @PostMapping("/{id}/draft")
    public R<ExamRecordDTO> draft(@PathVariable Long id,
                                  @RequestBody FinishPracticeRequest request) {
        return R.ok(examRecordService.saveDraft(id, StpUtil.getLoginIdAsLong(), request));
    }
}
