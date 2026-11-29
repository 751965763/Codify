package io.github.kevin.codify.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.stp.StpUtil;
import io.github.kevin.codify.common.PageResult;
import io.github.kevin.codify.common.R;
import io.github.kevin.codify.common.annotation.OperationLog;
import io.github.kevin.codify.common.enums.OperTypeEnum;
import io.github.kevin.codify.service.ExamRecordService;
import io.github.kevin.codify.web.dto.resp.ExamRecordDTO;
import io.github.kevin.codify.web.dto.query.ExamRecordQuery;
import io.github.kevin.codify.web.dto.req.CodePracticeStartRequest;
import io.github.kevin.codify.web.dto.req.FinishPracticeRequest;
import io.github.kevin.codify.web.dto.resp.GradeResultDTO;
import io.github.kevin.codify.web.dto.req.PracticeCodeSubmitRequest;
import io.github.kevin.codify.web.dto.req.StartPracticeRequest;
import io.github.kevin.codify.web.dto.req.TranscriptSaveRequest;
import io.github.kevin.codify.web.dto.resp.ScoreAdjustLogDTO;
import io.github.kevin.codify.web.dto.req.ScoreAdjustRequest;
import io.github.kevin.codify.web.dto.resp.SnapshotFileContentDTO;
import io.github.kevin.codify.web.dto.resp.SnapshotFileDTO;
import io.github.kevin.codify.web.dto.resp.TranscriptDTO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.validation.annotation.Validated;

/**
 * 上机练习记录 REST 控制器（V5 新增；V11 增加教师多维查询/改分/留痕/重跑端点）。
 */
@Validated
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
    @OperationLog(type = OperTypeEnum.ADD, value = "开始上机练习", menuName = "上机练习")
    @PostMapping("/start")
    public R<ExamRecordDTO> start(@Valid @RequestBody StartPracticeRequest request) {
        Long userId = StpUtil.getLoginIdAsLong();
        return R.ok(examRecordService.startExam(request.getQuestionId(), request.getHostId(),
                userId, request.getPracticeSessionId()));
    }

    @SaCheckPermission("exam:record:list")
    @GetMapping
    public R<PageResult<ExamRecordDTO>> page(
            @RequestParam(defaultValue = "1") @Min(1) long current,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) long size) {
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
    public R<PageResult<ExamRecordDTO>> search(@Valid ExamRecordQuery query) {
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
     * <p>学生角色持有 exam:practice；服务端同时校验 record 归属当前用户。
     */
    @SaCheckPermission("exam:practice")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "保存终端会话记录", menuName = "练习记录")
    @PutMapping("/{id}/transcript")
    public R<Void> saveTranscript(@PathVariable Long id,
                                  @Valid @RequestBody TranscriptSaveRequest request) {
        Long userId = StpUtil.getLoginIdAsLong();
        examRecordService.saveTranscript(id, userId, request.getTranscript());
        return R.ok();
    }

    /** 读取终端会话记录（V12，教师批阅）：返回 {@code {transcript}}，未上报时为空串。 */
    @SaCheckPermission("exam:paper:review")
    @GetMapping("/{id}/transcript")
    public R<TranscriptDTO> getTranscript(@PathVariable Long id) {
        String transcript = examRecordService.getTranscript(id);
        return R.ok(new TranscriptDTO(transcript != null ? transcript : ""));
    }

    // ==================== V14 新增：完成练习（学生端提交凭证并结束） ====================

    /**
     * 完成练习：学生提交截图 URL 列表 / 命令行结果（至少一类），服务端结束记录。
     * 学生角色没有 exam:grade，使用独立的 exam:practice 权限。
     */
    @SaCheckPermission("exam:practice")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "完成上机练习", menuName = "练习记录")
    @PostMapping("/{id}/finish")
    public R<ExamRecordDTO> finish(@PathVariable Long id,
                                   @Valid @RequestBody FinishPracticeRequest request) {
        return R.ok(examRecordService.finishPractice(id, StpUtil.getLoginIdAsLong(), request));
    }

    // ==================== V16 新增：暂存练习（保存凭证不结束记录） ====================

    /** V16 暂存练习：仅保存凭证（截图/命令行结果），不结束记录，可继续练习。 */
    @SaCheckPermission("exam:practice")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "暂存上机练习凭证", menuName = "练习记录")
    @PostMapping("/{id}/draft")
    public R<ExamRecordDTO> draft(@PathVariable Long id,
                                  @Valid @RequestBody FinishPracticeRequest request) {
        return R.ok(examRecordService.saveDraft(id, StpUtil.getLoginIdAsLong(), request));
    }

    // ==================== V17 新增：代码练习（编程工作台）+ 撤回 / 删除 / 提交回看 ====================

    /**
     * V17 开始代码练习：按课程取或建编程工作台工作区，创建/复用一条练习记录；
     * 前端据返回的 {@code workspaceId} 跳转 {@code /workspace/{id}} 在线编辑。
     */
    @SaCheckPermission("exam:practice")
    @OperationLog(type = OperTypeEnum.ADD, value = "开始代码练习", menuName = "上机练习")
    @PostMapping("/code-start")
    public R<ExamRecordDTO> codeStart(@Valid @RequestBody CodePracticeStartRequest request) {
        return R.ok(examRecordService.startCodePractice(request, StpUtil.getLoginIdAsLong()));
    }

    /** V17 提交代码练习：生成 SUBMIT 快照并置为已提交；撤回后可再次修改并重新提交。 */
    @SaCheckPermission("exam:practice")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "提交代码练习", menuName = "练习记录")
    @PostMapping("/{id}/submit-code")
    public R<ExamRecordDTO> submitCode(@PathVariable Long id,
                                      @Valid @RequestBody PracticeCodeSubmitRequest request) {
        return R.ok(examRecordService.submitCodePractice(id, StpUtil.getLoginIdAsLong(), request));
    }

    /** V17 撤回练习：教师端不再可见，本人可继续修改后重新提交。 */
    @SaCheckPermission("exam:practice")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "撤回练习记录", menuName = "练习记录")
    @PostMapping("/{id}/revoke")
    public R<ExamRecordDTO> revoke(@PathVariable Long id) {
        return R.ok(examRecordService.revokePractice(id, StpUtil.getLoginIdAsLong()));
    }

    /** V17 删除练习记录：仅本人（超管不限），考试作答记录不在此处理。 */
    @SaCheckPermission("exam:practice")
    @OperationLog(type = OperTypeEnum.DELETE, value = "删除练习记录", menuName = "练习记录")
    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable Long id) {
        examRecordService.deletePractice(id, StpUtil.getLoginIdAsLong());
        return R.ok();
    }

    /** V17 提交代码文件清单（回看入口，未提交代码返回空列表）。 */
    @SaCheckPermission("exam:record:list")
    @GetMapping("/{id}/code-files")
    public R<List<SnapshotFileDTO>> codeFiles(@PathVariable Long id) {
        return R.ok(examRecordService.listPracticeCodeFiles(id));
    }

    /** V17 读取提交代码中的单个文件（回看内容，路径为工作区相对路径）。 */
    @SaCheckPermission("exam:record:list")
    @GetMapping("/{id}/code-file")
    public R<SnapshotFileContentDTO> codeFile(@PathVariable Long id, @RequestParam String path) {
        return R.ok(examRecordService.readPracticeCodeFile(id, path));
    }
}
