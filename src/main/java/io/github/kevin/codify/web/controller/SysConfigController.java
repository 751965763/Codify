package io.github.kevin.codify.web.controller;

import cn.dev33.satoken.annotation.SaCheckRole;
import io.github.kevin.codify.common.R;
import io.github.kevin.codify.common.annotation.OperationLog;
import io.github.kevin.codify.common.enums.OperTypeEnum;
import io.github.kevin.codify.service.SysConfigService;
import io.github.kevin.codify.web.dto.req.SysConfigUpdateRequest;
import io.github.kevin.codify.web.dto.resp.SysConfigDTO;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 平台配置后台（Sprint 6，FR-09-03）。仅 super-admin 可读写。
 */
@RestController
@RequestMapping("/api/v1/admin/config")
@RequiredArgsConstructor
public class SysConfigController {

    /** 保留既有内部调用方使用的配置键常量。 */
    public static final class ConfigKeys {
        public static final String SHARE_EXPIRY_HOURS = SysConfigService.SHARE_EXPIRY_HOURS;
        public static final String SHARE_DEFAULT_SCOPE = SysConfigService.SHARE_DEFAULT_SCOPE;
        public static final String PREVIEW_CDN_ALLOWLIST = SysConfigService.PREVIEW_CDN_ALLOWLIST;
        public static final String WORKSPACE_QUOTA_BYTES = SysConfigService.WORKSPACE_QUOTA_BYTES;
        public static final String SNAPSHOT_RETAIN_COUNT = SysConfigService.SNAPSHOT_RETAIN_COUNT;
        public static final String ENGINEERING_ENABLED = SysConfigService.ENGINEERING_ENABLED;
    }

    private final SysConfigService sysConfigService;

    @SaCheckRole("super-admin")
    @GetMapping
    public R<List<SysConfigDTO>> list() {
        return R.ok(sysConfigService.list());
    }

    @SaCheckRole("super-admin")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "修改平台配置", menuName = "平台配置")
    @PutMapping
    public R<Void> put(@Valid @RequestBody SysConfigUpdateRequest request) {
        sysConfigService.put(request.getKey(), request.getValue() == null ? "" : request.getValue());
        return R.ok();
    }
}
