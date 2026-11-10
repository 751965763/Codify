package io.github.kevin.shellforge.service;

import io.github.kevin.shellforge.web.dto.AiConfigSaveRequest;
import io.github.kevin.shellforge.web.vo.AiConfigVO;
import java.util.Map;

/**
 * AI 配置业务服务接口（V7 新增）。
 *
 * <p>管理系统全局 AI 配置（单行，id=1）：查询、保存、测试连接。
 */
public interface AiConfigService {

    /**
     * 获取当前 AI 配置。
     *
     * @return 配置 VO（apiKey 脱敏），若无配置则返回各字段为空的默认对象
     */
    AiConfigVO get();

    /**
     * 保存 AI 配置（UPSERT id=1）。
     *
     * <p>若 apiKey 为空或仅含掩码字符，不更新 api_key_enc 字段。
     *
     * @param request 保存请求
     */
    void save(AiConfigSaveRequest request);

    /**
     * 测试 AI 配置连接。
     *
     * <p>发送简单 prompt 到大模型 API，验证网络连通性与 API Key 有效性。
     *
     * @param request 测试请求（含 provider/baseUrl/apiKey/modelName）
     * @return 包含 success（boolean）和 message（String）的 Map
     */
    Map<String, Object> test(AiConfigSaveRequest request);
}
