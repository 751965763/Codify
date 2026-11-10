import { requestClient } from '#/api/request';

/**
 * 操作日志 API（V6 新增）。
 *
 * <p>请求客户端已配置 baseURL=/api、成功码 0、responseReturn:'data'，
 * 因此此处路径相对 /api，返回结果直接为业务 data。
 */

/** 操作日志 DTO */
export interface SysOperationLogDTO {
  id: number;
  operUser: string;
  username: string;
  operPath: string;
  operType: string;
  operTime: string;
  operIp: string;
  userAgent: string;
  requestMethod: string;
  responseStatus: number;
  durationMs: number;
  operParam: string;
  createdAt: string;
}

/** 日志清理请求 */
export interface LogClearRequest {
  startDate: string;
  endDate: string;
}

/** 操作日志分页查询参数 */
export interface OperationLogPageParams {
  page: number;
  size: number;
  username?: string;
  operType?: string;
  keyword?: string;
  startTime?: string;
  endTime?: string;
}

/**
 * 分页查询操作日志。
 */
export function pageOperationLogs(params: OperationLogPageParams) {
  return requestClient.get<{
    records: SysOperationLogDTO[];
    total: number;
    current: number;
    size: number;
  }>('/operation-logs', { params });
}

/**
 * 按时间范围清理操作日志。
 */
export function clearOperationLogs(body: LogClearRequest) {
  return requestClient.delete<{ cleaned: number }>('/operation-logs', { data: body });
}

/**
 * 导出操作日志（返回全量列表，前端负责生成 xlsx）。
 */
export function exportOperationLogs(
  params: Omit<OperationLogPageParams, 'page' | 'size'>,
) {
  return requestClient.get<SysOperationLogDTO[]>('/operation-logs/export', { params });
}

export const operationLogApi = {
  page: pageOperationLogs,
  clear: clearOperationLogs,
  export: exportOperationLogs,
};
