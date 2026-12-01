package io.github.kevin.codify.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.github.kevin.codify.common.PageResult;
import io.github.kevin.codify.common.R;
import io.github.kevin.codify.common.annotation.OperationLog;
import io.github.kevin.codify.common.enums.OperTypeEnum;
import io.github.kevin.codify.service.MessageService;
import io.github.kevin.codify.web.dto.resp.MessageDTO;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/api/v1/messages")
@RequiredArgsConstructor
public class MessageController {

    private final MessageService messageService;

    @SaCheckPermission("self:message:view")
    @GetMapping
    public R<PageResult<MessageDTO>> list(@RequestParam(defaultValue = "1") @Min(1) long current,
                                    @RequestParam(defaultValue = "20") @Min(1) @Max(100) long size,
                                    @RequestParam(defaultValue = "false") boolean unreadOnly) {
        return R.ok(messageService.list(unreadOnly, current, size));
    }

    @SaCheckPermission("self:message:view")
    @GetMapping("/unread-count")
    public R<Map<String, Long>> unreadCount() {
        return R.ok(Map.of("count", messageService.unreadCount()));
    }

    @SaCheckPermission("self:message:update")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "标记消息已读", menuName = "消息中心")
    @PatchMapping("/{id}/read")
    public R<Void> markRead(@PathVariable Long id) {
        messageService.markRead(id);
        return R.ok();
    }

    @SaCheckPermission("self:message:update")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "全部消息已读", menuName = "消息中心")
    @PostMapping("/read-all")
    public R<Map<String, Integer>> markAllRead() {
        return R.ok(Map.of("updated", messageService.markAllRead()));
    }
}
