package io.github.kevin.codify.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.github.kevin.codify.common.PageResult;
import io.github.kevin.codify.common.R;
import io.github.kevin.codify.common.annotation.OperationLog;
import io.github.kevin.codify.common.enums.OperTypeEnum;
import io.github.kevin.codify.service.SysOperationLogService;
import io.github.kevin.codify.web.dto.req.LogClearRequest;
import io.github.kevin.codify.web.dto.resp.SysOperationLogDTO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.RestController;

/**
 * 操作日志控制器。
 *
 * <p>提供分页查询、批量清理、导出三个端点，逐一受 Sa-Token 权限保护。
 */
@Validated
@RestController
@RequestMapping("/api/operation-logs")
@RequiredArgsConstructor
public class SysOperationLogController {

    private final SysOperationLogService sysOperationLogService;

    /**
     * 分页查询操作日志。
     */
    @SaCheckPermission("log:list")
    @GetMapping
    public R<PageResult<SysOperationLogDTO>> list(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(required = false) String username,
            @RequestParam(required = false) String operType,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String startTime,
            @RequestParam(required = false) String endTime) {
        return R.ok(sysOperationLogService.page(page, size, username, operType,
                keyword, startTime, endTime));
    }

    /**
     * 按时间范围批量清理操作日志。
     */
    @SaCheckPermission("log:delete")
    @OperationLog(type = OperTypeEnum.DELETE, value = "清理操作日志", menuName = "操作日志")
    @DeleteMapping
    public R<Map<String, Integer>> clear(@Valid @RequestBody LogClearRequest request) {
        int cleaned = sysOperationLogService.clear(request);
        return R.ok(Map.of("cleaned", cleaned));
    }

    /**
     * 导出全量操作日志（不含 oper_param 详情）。
     */
    @SaCheckPermission("log:export")
    @GetMapping("/export")
    public R<List<SysOperationLogDTO>> export(
            @RequestParam(required = false) String username,
            @RequestParam(required = false) String operType,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String startTime,
            @RequestParam(required = false) String endTime) {
        return R.ok(sysOperationLogService.exportAll(username, operType, keyword,
                startTime, endTime));
    }
}
