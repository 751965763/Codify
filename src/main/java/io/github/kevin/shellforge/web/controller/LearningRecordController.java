package io.github.kevin.shellforge.web.controller;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.stp.StpUtil;
import io.github.kevin.shellforge.common.R;
import io.github.kevin.shellforge.entity.LearningRecord;
import io.github.kevin.shellforge.service.LearningRecordService;
import io.github.kevin.shellforge.web.dto.LearningCompleteRequest;
import io.github.kevin.shellforge.web.dto.LearningHeartbeatRequest;
import io.github.kevin.shellforge.web.dto.LearningRecordDTO;
import io.github.kevin.shellforge.web.dto.LearningStartRequest;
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
 * <p>端点仅要求登录（{@code @SaCheckLogin}），权限码 {@code learning:study} 入库备 RBAC。
 * 开始/续学、心跳累加、标记完成三端点均返回最新的 {@link LearningRecordDTO}。
 */
@RestController
@RequestMapping("/api/learning")
@RequiredArgsConstructor
public class LearningRecordController {

    private final LearningRecordService learningRecordService;

    @SaCheckLogin
    @PostMapping("/start")
    public R<LearningRecordDTO> start(@Valid @RequestBody LearningStartRequest request) {
        LearningRecord record = learningRecordService.startOrResume(request.getCardId(), currentUserId());
        return R.ok(toDTO(record));
    }

    @SaCheckLogin
    @PostMapping("/heartbeat")
    public R<LearningRecordDTO> heartbeat(@Valid @RequestBody LearningHeartbeatRequest request) {
        LearningRecord record =
                learningRecordService.accumulate(
                        request.getRecordId(),
                        request.getDeltaSec(),
                        request.getScrollRequired(),
                        request.getReadToBottom());
        return R.ok(toDTO(record));
    }

    @SaCheckLogin
    @PostMapping("/complete")
    public R<LearningRecordDTO> complete(@Valid @RequestBody LearningCompleteRequest request) {
        LearningRecord record =
                learningRecordService.complete(
                        request.getRecordId(),
                        request.getScrollRequired(),
                        request.getReadToBottom());
        return R.ok(toDTO(record));
    }

    private Long currentUserId() {
        try {
            if (StpUtil.isLogin()) {
                return StpUtil.getLoginIdAsLong();
            }
        } catch (Exception ignored) {
            // 未登录场景（端点已要求登录，正常不会进入）
        }
        return null;
    }

    private LearningRecordDTO toDTO(LearningRecord record) {
        LearningRecordDTO dto = new LearningRecordDTO();
        dto.setId(record.getId());
        dto.setCardId(record.getCardId());
        dto.setChapterId(record.getChapterId());
        dto.setStatus(record.getStatus());
        dto.setAccumulatedDurationSec(record.getAccumulatedDurationSec());
        dto.setRequiredDurationSec(record.getRequiredDurationSec());
        dto.setStartedAt(record.getStartedAt());
        dto.setCompletedAt(record.getCompletedAt());
        return dto;
    }
}
