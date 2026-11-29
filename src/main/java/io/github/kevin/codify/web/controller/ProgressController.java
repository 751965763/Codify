package io.github.kevin.codify.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.stp.StpUtil;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.common.R;
import io.github.kevin.codify.service.ProgressService;
import io.github.kevin.codify.web.vo.ChapterProgressVO;
import io.github.kevin.codify.web.vo.GlobalProgressVO;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 学习进度 REST 控制器。
 *
 * <p>返回全局进度 {@code global} 与章节维度进度 {@code chapters} 聚合结果。
 * 同时兼容 {@code /api/progress} 与 {@code /api/chapters/progress} 两个路径（前者为设计文档约定，
 * 后者为前端调用路径）。端点需个人进度权限 {@code self:progress:view}。
 */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class ProgressController {

    private final ProgressService progressService;

    @SaCheckPermission("self:progress:view")
    @GetMapping({"/progress", "/chapters/progress"})
    public R<Map<String, Object>> progress() {
        Long userId = currentUserId();
        GlobalProgressVO global = progressService.globalProgress(userId);
        List<ChapterProgressVO> chapters = progressService.chapterProgress(userId);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("global", global);
        data.put("chapters", chapters);
        return R.ok(data);
    }

    private Long currentUserId() {
        if (!StpUtil.isLogin()) {
            throw new BusinessException(ApiCode.UNAUTHORIZED, "未登录或登录已过期");
        }
        Long userId = StpUtil.getLoginIdAsLong();
        if (userId == null) {
            throw new BusinessException(ApiCode.UNAUTHORIZED, "未登录或登录已过期");
        }
        return userId;
    }
}
