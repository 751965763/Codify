package io.github.kevin.codify.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.github.kevin.codify.common.R;
import io.github.kevin.codify.common.annotation.OperationLog;
import io.github.kevin.codify.common.enums.OperTypeEnum;
import io.github.kevin.codify.service.AiConfigService;
import io.github.kevin.codify.web.dto.req.AiConfigSaveRequest;
import io.github.kevin.codify.web.vo.AiConfigVO;
import jakarta.validation.Valid;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * AI 配置控制器（V7 新增）。
 *
 * <p>提供 AI 配置的查询、保存、测试连接三个端点，受 Sa-Token 权限注解保护。
 */
@RestController
@RequestMapping("/api/ai-config")
@RequiredArgsConstructor
public class AiConfigController {

    private final AiConfigService aiConfigService;

    /** 获取当前 AI 配置（apiKey 脱敏回显） */
    @SaCheckPermission("ai:config")
    @GetMapping
    public R<AiConfigVO> getConfig() {
        return R.ok(aiConfigService.get());
    }

    /** 保存 AI 配置 */
    @SaCheckPermission("ai:config:save")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "保存AI配置", menuName = "AI配置")
    @PostMapping
    public R<Void> saveConfig(@RequestBody @Valid AiConfigSaveRequest request) {
        aiConfigService.save(request);
        return R.ok();
    }

    /** 测试 AI 配置连接 */
    @SaCheckPermission("ai:config")
    @OperationLog(type = OperTypeEnum.OTHER, value = "测试AI配置连接", menuName = "AI配置")
    @PostMapping("/test")
    public R<Map<String, Object>> testConnection(@RequestBody @Valid AiConfigSaveRequest request) {
        return R.ok(aiConfigService.test(request));
    }
}
