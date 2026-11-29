package io.github.kevin.codify.service.impl;

import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.entity.SysAiConfig;
import io.github.kevin.codify.mapper.SysAiConfigMapper;
import io.github.kevin.codify.security.AiAccessPolicy;
import io.github.kevin.codify.security.CryptoService;
import io.github.kevin.codify.service.AiConfigService;
import io.github.kevin.codify.web.dto.req.AiConfigSaveRequest;
import io.github.kevin.codify.web.vo.AiConfigVO;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

/**
 * AI 配置业务服务实现（V7 新增）。
 *
 * <p>管理系统全局 AI 配置（单行，id=1），包含查询（脱敏回显）、保存（UPSERT + API Key 加密）、
 * 测试连接（简单 prompt 到 OpenAI 兼容 API）三项核心功能。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiConfigServiceImpl implements AiConfigService {

    private final SysAiConfigMapper mapper;
    private final CryptoService cryptoService;
    private final RestTemplate restTemplate;
    private final AiAccessPolicy accessPolicy;
    private final AiConfigDataService dataService;

    /** 固定配置 ID，全局单行配置 */
    private static final long CONFIG_ID = 1L;

    @Override
    @Transactional(readOnly = true)
    public AiConfigVO get() {
        accessPolicy.authorizeConfig("ai:config");
        SysAiConfig config = mapper.selectById(CONFIG_ID);
        AiConfigVO vo = new AiConfigVO();
        if (config == null) {
            return vo;
        }
        vo.setId(config.getId());
        vo.setProvider(config.getProvider());
        vo.setBaseUrl(config.getBaseUrl());
        vo.setModelName(config.getModelName());
        vo.setTimeoutSeconds(config.getTimeoutSeconds());

        // 解密并脱敏 API Key
        String plainKey = cryptoService.decrypt(config.getApiKeyEnc());
        vo.setApiKeyMasked(maskApiKey(plainKey));
        return vo;
    }

    @Override
    @Transactional
    public void save(AiConfigSaveRequest request) {
        accessPolicy.authorizeConfig("ai:config:save");
        if (request == null) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "请求参数不能为空");
        }
        if (request.getProvider() == null || request.getProvider().isBlank()) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "大模型提供商不能为空");
        }
        if (request.getBaseUrl() == null || request.getBaseUrl().isBlank()) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "API Base URL 不能为空");
        }
        if (request.getModelName() == null || request.getModelName().isBlank()) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "模型名称不能为空");
        }

        LocalDateTime now = LocalDateTime.now();
        SysAiConfig existing = mapper.selectById(CONFIG_ID);

        // 判断是否需要更新 apiKey
        String newApiKeyEnc = null;
        if (isApiKeyChanged(request.getApiKey())) {
            newApiKeyEnc = cryptoService.encrypt(request.getApiKey());
        } else if (existing != null) {
            // 保留原 Key
            newApiKeyEnc = existing.getApiKeyEnc();
        } else {
            // 新增时 Key 不能为空
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "API Key 不能为空");
        }

        SysAiConfig config = new SysAiConfig();
        config.setId(CONFIG_ID);
        config.setProvider(request.getProvider());
        config.setBaseUrl(request.getBaseUrl());
        config.setApiKeyEnc(newApiKeyEnc);
        config.setModelName(request.getModelName());
        config.setTimeoutSeconds(request.getTimeoutSeconds() != null ? request.getTimeoutSeconds() : 60);

        if (existing == null) {
            // 新增
            config.setCreatedAt(now);
            config.setUpdatedAt(now);
            mapper.insert(config);
        } else {
            // 更新
            config.setCreatedAt(existing.getCreatedAt());
            config.setUpdatedAt(now);
            mapper.updateById(config);
        }
    }

    @Override
    public Map<String, Object> test(AiConfigSaveRequest request) {
        accessPolicy.authorizeConfig("ai:config");
        Map<String, Object> result = new LinkedHashMap<>();
        if (request == null || request.getBaseUrl() == null || request.getBaseUrl().isBlank()) {
            result.put("success", false);
            result.put("message", "Base URL 不能为空");
            return result;
        }

        try {
            String apiKey = request.getApiKey();
            if (apiKey == null || apiKey.isBlank()) {
                result.put("success", false);
                result.put("message", "请先填写 API Key");
                return result;
            }

            // 如果前端传的是脱敏掩码（保存后刷新页面回填），从数据库取真实 Key
            if (!isApiKeyChanged(apiKey)) {
                String encryptedKey = dataService.findApiKeyEnc();
                if (encryptedKey != null) {
                    apiKey = cryptoService.decrypt(encryptedKey);
                }
            }
            if (apiKey == null || apiKey.isBlank()) {
                result.put("success", false);
                result.put("message", "请先填写 API Key");
                return result;
            }

            String base = request.getBaseUrl().replaceAll("/+$", "");
            String url = base.endsWith("/v1") ? base + "/chat/completions" : base + "/v1/chat/completions";
            String modelName = request.getModelName() != null && !request.getModelName().isBlank()
                    ? request.getModelName() : "gpt-3.5-turbo";

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.setBearerAuth(apiKey);

            String requestBody = String.format(
                    "{\"model\":\"%s\",\"messages\":[{\"role\":\"user\",\"content\":\"请回复OK\"}],\"temperature\":1,\"max_tokens\":10}",
                    modelName);

            HttpEntity<String> entity = new HttpEntity<>(requestBody, headers);
            ResponseEntity<String> response = restTemplate.postForEntity(url, entity, String.class);

            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                result.put("success", true);
                result.put("message", "连接成功！模型返回正常。");
            } else {
                result.put("success", false);
                result.put("message", "连接失败：HTTP " + response.getStatusCode().value());
            }
        } catch (RestClientException e) {
            log.warn("AI 配置测试连接失败", e);
            result.put("success", false);
            result.put("message", "连接失败：" + extractErrorMessage(e));
        } catch (Exception e) {
            log.warn("AI 配置测试连接异常", e);
            result.put("success", false);
            result.put("message", "连接失败：" + e.getMessage());
        }
        return result;
    }

    // ---- 内部工具方法 ----

    /**
     * 对 API Key 进行脱敏处理。
     *
     * <p>规则：保留前 3 字符 + **** + 后 4 字符，如 "sk-****xxxx"。
     * 若明文长度不足 8 字符，则仅显示 "****"。
     */
    private String maskApiKey(String plainKey) {
        if (plainKey == null || plainKey.isEmpty()) {
            return "";
        }
        if (plainKey.length() <= 7) {
            return "****";
        }
        return plainKey.substring(0, 3) + "****" + plainKey.substring(plainKey.length() - 4);
    }

    /**
     * 判断 API Key 是否需要更新。
     *
     * @param apiKey 前端传入的 API Key（明文）
     * @return true 需要更新，false 保留原值
     */
    private boolean isApiKeyChanged(String apiKey) {
        if (apiKey == null || apiKey.isBlank()) {
            return false;
        }
        // 若仅含掩码字符（*），不更新
        String trimmed = apiKey.trim();
        return !trimmed.matches("^[*]+$") && !trimmed.equals("****");
    }

    /**
     * 从 RestClientException 中提取友好的错误信息。
     */
    private String extractErrorMessage(RestClientException e) {
        String msg = e.getMessage();
        if (msg == null) {
            return "未知网络错误";
        }
        // 提取常见错误模式
        if (msg.contains("Connect timed out") || msg.contains("connect timed out")) {
            return "连接超时，请检查 Base URL 是否正确";
        }
        if (msg.contains("Read timed out") || msg.contains("read timed out")) {
            return "读取超时，模型响应过慢";
        }
        if (msg.contains("401")) {
            return "认证失败（401），请检查 API Key 是否正确";
        }
        if (msg.contains("403")) {
            return "无权限访问（403），请检查 API Key 权限";
        }
        if (msg.contains("404")) {
            return "接口不存在（404），请检查 Base URL 是否正确";
        }
        // 截断过长消息
        if (msg.length() > 200) {
            msg = msg.substring(0, 200) + "...";
        }
        return msg;
    }
}
