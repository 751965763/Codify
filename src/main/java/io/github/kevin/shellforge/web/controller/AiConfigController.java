package io.github.kevin.shellforge.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.github.kevin.shellforge.common.R;
import io.github.kevin.shellforge.service.AiConfigService;
import io.github.kevin.shellforge.web.dto.AiConfigSaveRequest;
import io.github.kevin.shellforge.web.vo.AiConfigVO;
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
    @PostMapping
    public R<Void> saveConfig(@RequestBody AiConfigSaveRequest request) {
        aiConfigService.save(request);
        return R.ok();
    }

    /** 测试 AI 配置连接 */
    @SaCheckPermission("ai:config")
    @PostMapping("/test")
    public R<Map<String, Object>> testConnection(@RequestBody AiConfigSaveRequest request) {
        return R.ok(aiConfigService.test(request));
    }
}
