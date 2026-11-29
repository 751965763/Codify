package io.github.kevin.codify.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.stp.StpUtil;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.common.R;
import io.github.kevin.codify.common.annotation.OperationLog;
import io.github.kevin.codify.common.enums.OperTypeEnum;
import io.github.kevin.codify.service.LearningRecordService;
import io.github.kevin.codify.web.dto.req.LearningCompleteRequest;
import io.github.kevin.codify.web.dto.req.LearningHeartbeatRequest;
import io.github.kevin.codify.web.dto.resp.LearningRecordDTO;
import io.github.kevin.codify.web.dto.req.LearningStartRequest;
import jakarta.validation.Valid;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 学习记录 REST 控制器（计时 / 完成）。
 *
 * <p>端点需个人学习权限 {@code self:learning:manage}，仅操作当前用户自己的学习记录。
 * 开始/续学、心跳累加、标记完成三端点均返回最新的 {@link LearningRecordDTO}。
 */
@RestController
@RequestMapping("/api/learning")
@RequiredArgsConstructor
public class LearningRecordController {

    private final LearningRecordService learningRecordService;

    @SaCheckPermission("self:learning:manage")
    @OperationLog(type = OperTypeEnum.ADD, value = "开始学习", menuName = "学习卡片")
    @PostMapping("/start")
    public R<LearningRecordDTO> start(@Valid @RequestBody LearningStartRequest request) {
        return R.ok(learningRecordService.startOrResume(request.getCardId(), currentUserId()));
    }

    @SaCheckPermission("self:learning:manage")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "更新学习时长", menuName = "学习卡片")
    @PostMapping("/heartbeat")
    public R<LearningRecordDTO> heartbeat(@Valid @RequestBody LearningHeartbeatRequest request) {
        return R.ok(learningRecordService.accumulate(
                request.getRecordId(),
                currentUserId(),
                request.getDeltaSec(),
                request.getScrollRequired(),
                request.getReadToBottom()));
    }

    @SaCheckPermission("self:learning:manage")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "完成学习", menuName = "学习卡片")
    @PostMapping("/complete")
    public R<LearningRecordDTO> complete(@Valid @RequestBody LearningCompleteRequest request) {
        return R.ok(learningRecordService.complete(
                request.getRecordId(),
                currentUserId(),
                request.getScrollRequired(),
                request.getReadToBottom()));
    }

    private Long currentUserId() {
        if (!StpUtil.isLogin()) {
            throw new BusinessException(ApiCode.UNAUTHORIZED, "未登录或登录已过期");
        }
        return StpUtil.getLoginIdAsLong();
    }

}
