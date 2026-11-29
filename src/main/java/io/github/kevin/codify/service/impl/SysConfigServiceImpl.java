package io.github.kevin.codify.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.entity.SysConfig;
import io.github.kevin.codify.mapper.SysConfigMapper;
import io.github.kevin.codify.service.SysConfigService;
import io.github.kevin.codify.web.dto.resp.SysConfigDTO;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SysConfigServiceImpl implements SysConfigService {

    private final SysConfigMapper sysConfigMapper;

    @Override
    @Transactional(readOnly = true)
    public List<SysConfigDTO> list() {
        return sysConfigMapper.selectList(new LambdaQueryWrapper<SysConfig>()
                        .orderByAsc(SysConfig::getConfigKey))
                .stream().map(this::toDTO).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public String get(String key, String defaultValue) {
        SysConfig config = sysConfigMapper.selectOne(
                new LambdaQueryWrapper<SysConfig>().eq(SysConfig::getConfigKey, key));
        return config == null ? defaultValue : config.getConfigValue();
    }

    @Override
    @Transactional
    public void put(String key, String value) {
        if (key == null || key.isBlank()) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "key 不能为空");
        }
        String actualValue = value == null ? "" : value;
        SysConfig existing = sysConfigMapper.selectOne(
                new LambdaQueryWrapper<SysConfig>().eq(SysConfig::getConfigKey, key));
        if (existing == null) {
            existing = new SysConfig();
            existing.setConfigKey(key);
            existing.setUpdatedBy(StpUtil.getLoginIdAsLong());
            sysConfigMapper.insert(existing);
        }
        existing.setConfigValue(actualValue);
        existing.setUpdatedBy(StpUtil.getLoginIdAsLong());
        existing.setUpdatedAt(LocalDateTime.now());
        if (existing.getId() == null) {
            sysConfigMapper.insert(existing);
        } else {
            sysConfigMapper.updateById(existing);
        }
    }

    private SysConfigDTO toDTO(SysConfig config) {
        return new SysConfigDTO(config.getId(), config.getConfigKey(), config.getConfigValue(),
                config.getDescription(), config.getUpdatedBy(), config.getUpdatedAt());
    }
}
