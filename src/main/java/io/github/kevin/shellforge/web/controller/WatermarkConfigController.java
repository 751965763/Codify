package io.github.kevin.shellforge.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.github.kevin.shellforge.common.R;
import io.github.kevin.shellforge.service.WatermarkConfigService;
import io.github.kevin.shellforge.web.dto.WatermarkConfigUpdateRequest;
import io.github.kevin.shellforge.web.vo.WatermarkConfigVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 水印配置控制器。
 *
 * <p>GET 端点无 {@code @SaCheckPermission}，任何已登录用户可读取配置（用于页面加载时应用水印）。
 * PUT 端点需 {@code watermark:update} 权限，仅管理员可修改。
 */
@RestController
@RequestMapping("/api/watermark-config")
@RequiredArgsConstructor
public class WatermarkConfigController {

    private final WatermarkConfigService watermarkConfigService;

    /**
     * 获取当前水印配置。
     *
     * <p>任何已登录用户可调用（SaInterceptor 仅校验登录状态）。
     *
     * @return 水印配置 VO
     */
    @GetMapping
    public R<WatermarkConfigVO> get() {
        return R.ok(watermarkConfigService.get());
    }

    /**
     * 保存水印配置（仅 watermark:update 权限）。
     *
     * @param request 配置更新请求
     * @return 空响应
     */
    @SaCheckPermission("watermark:update")
    @PutMapping
    public R<Void> save(@Valid @RequestBody WatermarkConfigUpdateRequest request) {
        watermarkConfigService.save(request);
        return R.ok();
    }
}
