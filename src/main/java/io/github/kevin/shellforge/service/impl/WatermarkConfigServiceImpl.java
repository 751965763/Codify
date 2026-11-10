package io.github.kevin.shellforge.service.impl;

import io.github.kevin.shellforge.common.ApiCode;
import io.github.kevin.shellforge.common.BusinessException;
import io.github.kevin.shellforge.entity.WatermarkConfig;
import io.github.kevin.shellforge.mapper.WatermarkConfigMapper;
import io.github.kevin.shellforge.service.WatermarkConfigService;
import io.github.kevin.shellforge.web.dto.WatermarkConfigUpdateRequest;
import io.github.kevin.shellforge.web.vo.WatermarkConfigVO;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 水印配置服务实现。
 *
 * <p>单行配置表（id=1）UPSERT 模式，参照 {@link AiConfigServiceImpl}。
 * 校验 rotate 合法值与 globalAlpha 范围后落库。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WatermarkConfigServiceImpl implements WatermarkConfigService {

    private static final long CONFIG_ID = 1L;
    private static final Set<Integer> VALID_ROTATES = Set.of(0, 30, -30, 90);

    private final WatermarkConfigMapper mapper;

    @Override
    @Transactional(readOnly = true)
    public WatermarkConfigVO get() {
        WatermarkConfig config = mapper.selectById(CONFIG_ID);
        WatermarkConfigVO vo = new WatermarkConfigVO();
        if (config == null) {
            // 安全降级：表未初始化时返回禁用默认值
            vo.setEnabled(0);
            vo.setContent("ShellForge");
            vo.setFontColor("rgba(0,0,0,0.12)");
            vo.setFontSize("16px");
            vo.setRows(2);
            vo.setRotate(30);
            vo.setGlobalAlpha(BigDecimal.valueOf(0.25));
            return vo;
        }
        vo.setId(config.getId());
        vo.setEnabled(config.getEnabled());
        vo.setContent(config.getContent());
        vo.setFontColor(config.getFontColor());
        vo.setFontSize(config.getFontSize());
        vo.setRows(config.getRows());
        vo.setRotate(config.getRotate());
        vo.setGlobalAlpha(config.getGlobalAlpha());
        vo.setUpdatedAt(config.getUpdatedAt());
        return vo;
    }

    @Override
    @Transactional
    public void save(WatermarkConfigUpdateRequest request) {
        if (request == null) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "请求参数不能为空");
        }

        // 校验 rotate
        Integer rotate = request.getRotate();
        if (rotate == null || !VALID_ROTATES.contains(rotate)) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR,
                    "旋转角度必须为 0/30/-30/90");
        }

        // 校验 globalAlpha
        BigDecimal alpha = request.getGlobalAlpha();
        if (alpha == null) {
            alpha = BigDecimal.valueOf(0.25);
        }
        if (alpha.compareTo(BigDecimal.ZERO) < 0 || alpha.compareTo(BigDecimal.ONE) > 0) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR,
                    "不透明度必须在 0-1 之间");
        }

        LocalDateTime now = LocalDateTime.now();
        WatermarkConfig existing = mapper.selectById(CONFIG_ID);

        WatermarkConfig config = new WatermarkConfig();
        config.setId(CONFIG_ID);
        config.setEnabled(request.getEnabled() != null ? request.getEnabled() : 1);
        config.setContent(request.getContent());
        config.setFontColor(request.getFontColor());
        config.setFontSize(request.getFontSize());
        config.setRows(request.getRows());
        config.setRotate(rotate);
        config.setGlobalAlpha(alpha);

        if (existing == null) {
            config.setCreatedAt(now);
            config.setUpdatedAt(now);
            mapper.insert(config);
            log.info("水印配置已初始化");
        } else {
            config.setCreatedAt(existing.getCreatedAt());
            config.setUpdatedAt(now);
            mapper.updateById(config);
            log.info("水印配置已更新");
        }
    }
}
