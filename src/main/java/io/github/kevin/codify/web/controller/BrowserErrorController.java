package io.github.kevin.codify.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.github.kevin.codify.common.R;
import io.github.kevin.codify.common.annotation.OperationLog;
import io.github.kevin.codify.common.enums.OperTypeEnum;
import io.github.kevin.codify.service.BrowserErrorService;
import io.github.kevin.codify.web.dto.req.BrowserErrorReportRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 浏览器错误上报（SRS：POST /api/v1/browser-errors，FR-06-03 前置管道）。
 */
@RestController
@RequestMapping("/api/v1/browser-errors")
@RequiredArgsConstructor
public class BrowserErrorController {

    private final BrowserErrorService browserErrorService;

    /** 批量上报（须登录，绑定当前用户会话；workspace 由前端上下文带入）。 */
    @SaCheckPermission("self:browser-error:report")
    @OperationLog(type = OperTypeEnum.ADD, value = "上报浏览器错误", menuName = "Coding工作台")
    @PostMapping
    public R<Integer> report(@Valid @RequestBody BrowserErrorReportRequest request) {
        return R.ok(browserErrorService.report(request));
    }
}
