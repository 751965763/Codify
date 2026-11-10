package io.github.kevin.shellforge.service;

import io.github.kevin.shellforge.web.dto.WatermarkConfigUpdateRequest;
import io.github.kevin.shellforge.web.vo.WatermarkConfigVO;

/**
 * 水印配置服务接口。
 *
 * <p>管理系统全局水印配置（单行，id=1）。任何已登录用户可读取配置，
 * 仅拥有 {@code watermark:update} 权限的管理员可保存。
 */
public interface WatermarkConfigService {

    /**
     * 获取当前水印配置。无配置时返回禁用默认值。
     *
     * @return 水印配置 VO
     */
    WatermarkConfigVO get();

    /**
     * 保存水印配置（UPSERT id=1）。
     *
     * @param request 配置更新请求
     */
    void save(WatermarkConfigUpdateRequest request);
}
