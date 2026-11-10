import { requestClient } from '#/api/request';

/** 水印配置返回 VO */
export interface WatermarkConfigVO {
  id: number;
  /** 1=启用 0=禁用 */
  enabled: number;
  content: string;
  fontColor: string;
  fontSize: string;
  rows: number;
  /** 0=水平 30=对角 -30=反向对角 90=垂直 */
  rotate: number;
  globalAlpha: number;
  updatedAt?: string;
}

/** 水印配置更新请求 */
export interface WatermarkConfigUpdateRequest {
  enabled?: number;
  content: string;
  fontColor: string;
  fontSize: string;
  rows: number;
  rotate: number;
  globalAlpha?: number;
}

/** 获取水印配置（任何已登录用户可调用） */
export function getWatermarkConfig() {
  return requestClient.get<WatermarkConfigVO>('/watermark-config');
}

/** 保存水印配置（需 watermark:update 权限） */
export function saveWatermarkConfig(data: WatermarkConfigUpdateRequest) {
  return requestClient.put<void>('/watermark-config', data);
}

export const watermarkConfigApi = {
  get: getWatermarkConfig,
  save: saveWatermarkConfig,
};
