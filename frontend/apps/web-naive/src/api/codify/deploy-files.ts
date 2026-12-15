/**
 * 部署文件管理 API（容器内挂载的部署目录，非 SSH/SFTP 远程主机）。
 *
 * <p>requestClient 已配置 baseURL=/api、成功码 0、responseReturn:'data'，
 * 下列路径相对 /api，返回值直接为业务 data。
 *
 * <p>权限码沿用文件管理：
 * exam:file:list / upload / download / mkdir / rename / delete
 */
import { useAppConfig } from '@vben/hooks';
import { useAccessStore } from '@vben/stores';

import { requestClient } from '#/api/request';
import type {
  FileEntry,
  FileListResult,
} from '#/api/codify/file-manager';

export type { FileEntry, FileListResult };

/** 目录列表查询参数（无 hostId，根固定为挂载的部署目录）。 */
export interface DeployFileListParams {
  path: string;
  page: number;
  size: number;
  sortBy: string;
  sortOrder: string;
}

/** mkdir / rename / delete 请求体。 */
export interface DeployFileOperationRequest {
  path: string;
  name?: string;
  isDir?: boolean;
}

const { apiURL } = useAppConfig(import.meta.env, import.meta.env.PROD);

/** 分页浏览部署目录。 */
export function listDeployFiles(params: DeployFileListParams) {
  return requestClient.get<FileListResult>('/deploy-files/list', { params });
}

/** 新建文件夹。 */
export function mkdirDeployFolder(body: DeployFileOperationRequest) {
  return requestClient.post<FileEntry>('/deploy-files/mkdir', body);
}

/** 重命名（path=原路径，name=新名称）。 */
export function renameDeployEntry(body: DeployFileOperationRequest) {
  return requestClient.post<FileEntry>('/deploy-files/rename', body);
}

/** 删除文件 / 目录（目录由后端递归删除）。 */
export function deleteDeployEntry(body: DeployFileOperationRequest) {
  return requestClient.post('/deploy-files/delete', body);
}

/** 上传文件到指定目录。 */
export async function uploadDeployFile(
  path: string,
  file: File,
): Promise<FileEntry> {
  const url = `/deploy-files/upload?path=${encodeURIComponent(path)}`;
  const res: any = await requestClient.upload(url, { file });
  return (res?.data?.data ?? res?.data ?? res) as FileEntry;
}

/**
 * 下载部署目录文件。
 *
 * <p>必须使用原生 fetch 手动注入 Bearer：{@code <a href>} 无法带鉴权头，
 * 而 requestClient 的解包拦截器会把二进制流当作 JSON 处理。
 */
export async function downloadDeployFile(
  path: string,
  filename: string,
): Promise<void> {
  try {
    const token = useAccessStore().accessToken;
    const url = `${apiURL}/deploy-files/download?path=${encodeURIComponent(path)}`;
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
        // 忽略解析失败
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
    throw error instanceof Error ? error : new Error('下载失败');
  }
}
