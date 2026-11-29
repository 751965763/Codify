package io.github.kevin.codify.service.impl;

import io.github.kevin.codify.entity.SysAiConfig;
import io.github.kevin.codify.mapper.SysAiConfigMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** AI 配置测试连接的独立只读数据边界，避免 HTTP 调用借用数据库事务。 */
@Service
@RequiredArgsConstructor
public class AiConfigDataService {

    private final SysAiConfigMapper mapper;

    @Transactional(readOnly = true)
    public String findApiKeyEnc() {
        SysAiConfig config = mapper.selectById(1L);
        return config == null ? null : config.getApiKeyEnc();
    }
}
