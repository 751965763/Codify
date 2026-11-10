/**
 * V15 远程文件管理 API。
 *
 * <p>requestClient 已配置 baseURL=/api、成功码 0、responseReturn:'data'，
 * 因此下列路径均相对 /api，返回值直接为业务 data（无需再取 .data）。
 *
 * <p>权限码（前后端严格一致）：
 * exam:file:list / exam:file:upload / exam:file:download /
 * exam:file:mkdir / exam:file:rename / exam:file:delete
 */
import { useAppConfig } from '@vben/hooks';
import { useAccessStore } from '@vben/stores';

import { requestClient } from '#/api/request';
import type { HostDTO } from '#/api/shellforge/host';

/** 文件条目类型：目录 / 普通文件 / 链接 */
export type FileEntryType = 'DIR' | 'FILE' | 'LINK';

/** 远程文件/目录条目 */
export interface FileEntry {
  /** 名称（不含路径） */
  name: string;
  /** 绝对路径 */
  path: string;
  type: FileEntryType;
  /** 字节数，目录通常为 0 */
  size: number;
  /** 最后修改时间 yyyy-MM-dd HH:mm:ss */
  lastModified: string;
  /** 权限字符串，如 drwxr-xr-x */
  permissions: string;
}

/** 文件列表分页结果 */
export interface FileListResult {
  records: FileEntry[];
  total: number;
  current: number;
  size: number;
}

/** 文件列表查询参数 */
export interface FileListParams {
  hostId: number;
  path: string;
  page: number;
  size: number;
  sortBy: string;
  sortOrder: string;
}

/** 文件操作请求。mkdir/rename 需要 name，delete 不需要。 */
export interface FileOperationRequest {
  hostId: number;
  path: string;
  name?: string;
}

const { apiURL } = useAppConfig(import.meta.env, import.meta.env.PROD);

/**
 * 获取可用 SSH 主机列表（GET /file-manager/hosts）。
 * 权限：exam:file:list
 */
export function listFileHosts() {
  return requestClient.get<HostDTO[]>('/file-manager/hosts');
}

/**
 * 分页浏览远程目录（GET /file-manager/list）。
 * 权限：exam:file:list
 */
export function listFiles(params: FileListParams) {
  return requestClient.get<FileListResult>('/file-manager/list', { params });
}

/**
 * 新建文件夹（POST /file-manager/mkdir）。
 * 权限：exam:file:mkdir
 */
export function mkdirFolder(body: FileOperationRequest) {
  return requestClient.post<FileEntry>('/file-manager/mkdir', body);
}

/**
 * 重命名（POST /file-manager/rename）。
 * path=原路径，name=新名字（仅名称，不含路径分隔符）。
 * 权限：exam:file:rename
 */
export function renameEntry(body: FileOperationRequest) {
  return requestClient.post<FileEntry>('/file-manager/rename', body);
}

/**
 * 删除（POST /file-manager/delete）。
 * 后端自行判断目标是否为目录并递归删除。
 * 权限：exam:file:delete
 */
export function deleteEntry(body: FileOperationRequest) {
  return requestClient.post('/file-manager/delete', body);
}

/**
 * 上传文件（POST /file-manager/upload，multipart/form-data）。
 * requestClient.upload 会自动把 { file } 组装成 FormData 并设置 multipart 头。
 * 权限：exam:file:upload
 */
export async function uploadFile(
  hostId: number,
  path: string,
  file: File,
): Promise<FileEntry> {
  const url = `/file-manager/upload?hostId=${hostId}&path=${encodeURIComponent(path)}`;
  const res: any = await requestClient.upload(url, { file });
  // requestClient 已解包业务 data；此处兼容个别情况下的 { data: ... } 嵌套结构
  return (res?.data?.data ?? res?.data ?? res) as FileEntry;
}

/**
 * 下载文件（GET /file-manager/download）。
 *
 * <p>必须自行 fetch + Blob 而不能走 <a href> 或 requestClient：
 * 1) requestClient 的请求拦截器统一注入 Authorization: Bearer <token>，
 *    <a href> 无法带该头，Sa-Token 会判定未登录；
 * 2) requestClient 的 responseReturn:'data' + 解包拦截器会把二进制流当 JSON 解包，
 *    baseRequestClient 又是裸客户端没有 token 拦截器，两者都不适用；
 * 因此这里用原生 fetch，手动从 accessStore 读取 token 拼到请求头。
 *
 * <p>异常统一抛出，交由页面 catch 后用 message.error 提示。
 * 权限：exam:file:download
 */
export async function downloadFile(
  hostId: number,
  path: string,
  filename: string,
): Promise<void> {
  try {
    const token = useAccessStore().accessToken;
    const url = `${apiURL}/file-manager/download?hostId=${hostId}&path=${encodeURIComponent(path)}`;
    const resp = await fetch(url, {
      headers: { Authorization: `Bearer ${token ?? ''}` },
    });
    if (!resp.ok) {
      let msg = `下载失败 (${resp.status})`;
      try {
        const j = await resp.json();
        msg = j?.message ?? msg;
      } catch {
        // 非 JSON 错误响应，使用默认文案
      }
      throw new Error(msg);
    }
    // 后端成功下载必带 Content-Disposition: attachment；
    // 业务/鉴权异常由 GlobalExceptionHandler 以 HTTP 200 + JSON(R) 返回、无该 header，
    // 因此不能靠 HTTP 状态码判错。用「无 attachment 且 content-type 为 JSON」联合判据，
    // 既覆盖错误体，又不会把 content-type 恰为 application/json 的正常文件误判为错误。
    const disposition = resp.headers.get('content-disposition') ?? '';
    const contentType = resp.headers.get('content-type') ?? '';
    if (
      !disposition.toLowerCase().includes('attachment') &&
      contentType.includes('application/json')
    ) {
      let msg = '下载失败';
      try {
        const j = await resp.json();
        msg = j?.message ?? msg;
      } catch {
        // 忽略解析失败，使用默认文案
      }
      throw new Error(msg);
    }
    const blob = await resp.blob();
    const downloadUrl = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = downloadUrl;
    link.download = filename;
    document.body.appendChild(link);
    link.click();
    link.remove();
    URL.revokeObjectURL(downloadUrl);
  } catch (error) {
    // 统一交回页面提示，保证调用方能拿到 message
    throw error instanceof Error ? error : new Error('下载失败');
  }
}
