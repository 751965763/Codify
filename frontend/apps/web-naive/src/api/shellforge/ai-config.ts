import { requestClient } from '#/api/request';

/** AI 配置返回 VO（apiKey 脱敏） */
export interface AiConfigVO {
  id: number;
  provider: string;
  baseUrl: string;
  apiKeyMasked: string; // 脱敏回显，如 "sk-****xxxx"
  modelName: string;
}

/** AI 配置保存/测试请求 */
export interface AiConfigSaveRequest {
  provider: string;
  baseUrl: string;
  apiKey: string; // 明文或空（空=不修改）
  modelName: string;
}

/** 测试连接返回结果 */
export interface AiConfigTestResult {
  success: boolean;
  message: string;
}

/**
 * AI 配置 API（V7 新增）。
 */
export function getAiConfig() {
  return requestClient.get<AiConfigVO>('/ai-config');
}

export function saveAiConfig(data: AiConfigSaveRequest) {
  return requestClient.post<void>('/ai-config', data);
}

export function testAiConfig(data: AiConfigSaveRequest) {
  return requestClient.post<AiConfigTestResult>('/ai-config/test', data);
}

export const aiConfigApi = {
  get: getAiConfig,
  save: saveAiConfig,
  test: testAiConfig,
};
