/**
 * 通用前端客户端导出工具（CSV）。
 *
 * <p>说明：本期统一采用纯前端 CSV 导出（Blob + URL.createObjectURL），
 * 不依赖任何第三方库（如 xlsx），规避沙箱/离线环境无法安装依赖的风险。
 * 通过 BOM(\uFEFF) 前缀解决 Excel 打开中文乱码问题。
 */
/** 导出列定义 */
export interface ExportColumn<T = Record<string, any>> {
  /** 中文表头 */
  title: string;
  /** 数据字段路径，支持 'a.b' 形式 */
  dataIndex: string;
  /** 可选格式化（状态转文本、时间格式化等）；返回值将写入单元格 */
  formatter?: (value: any, row: T) => string | number | null | undefined;
}

/** 导出参数 */
export interface ExportOptions<T = Record<string, any>> {
  /** 文件名（不含扩展名，自动追加 .csv） */
  filename: string;
  /** 列定义（表头、字段、格式化） */
  columns: ExportColumn<T>[];
  /** 全量数据 */
  data: T[];
  /** 导出格式；本期固定为 csv（xlsx 未引入第三方依赖，统一走 csv） */
  format?: 'xlsx' | 'csv';
}

/** 按路径取值，支持 'a.b.c' */
function getValueByPath(obj: any, path: string): any {
  if (obj == null || !path) {
    return undefined;
  }
  return path
    .split('.')
    .reduce<any>((acc, key) => (acc == null ? undefined : acc[key]), obj);
}

/** 将任意值转为 CSV 单元格文本 */
function resolveCell(value: any): string {
  if (value === null || value === undefined) {
    return '';
  }
  if (value === true) {
    return '是';
  }
  if (value === false) {
    return '否';
  }
  return String(value);
}

/** 转义 CSV 单元格（含逗号/引号/换行时需用双引号包裹，内部引号转义为双引号） */
function escapeCell(cell: string): string {
  if (/[",\n\r]/.test(cell)) {
    return `"${cell.replace(/"/g, '""')}"`;
  }
  return cell;
}

/** 构建 CSV 文本（含 BOM） */
function buildCsvContent<T>(opts: ExportOptions<T>): string {
  const headers = opts.columns.map((col) => col.title);
  const rows = (opts.data ?? []).map((row) =>
    opts.columns.map((col) => {
      let raw: any = getValueByPath(row, col.dataIndex);
      if (col.formatter) {
        raw = col.formatter(raw, row);
      }
      return resolveCell(raw);
    }),
  );
  const lines = [headers.map(escapeCell).join(',')];
  for (const row of rows) {
    lines.push(row.map(escapeCell).join(','));
  }
  // \uFEFF BOM 解决 Excel 中文乱码；encodeURIComponent 亦可用于 data URI 方案
  return '﻿' + lines.join('\r\n');
}

/**
 * 前端客户端导出表格为 CSV 文件并触发下载。
 *
 * @param opts 导出选项（文件名 / 列定义 / 全量数据）
 */
export function exportTable<T = Record<string, any>>(opts: ExportOptions<T>): void {
  if (!opts || !opts.columns || !opts.columns.length) {
    return;
  }
  const content = buildCsvContent(opts);
  // 纯前端 Blob 导出，避免引入第三方依赖
  const blob = new Blob([content], { type: 'text/csv;charset=utf-8;' });
  const url = URL.createObjectURL(blob);
  const safeName = (opts.filename || 'export').replace(/[\\/:*?"<>|]/g, '_');
  const link = document.createElement('a');
  link.href = url;
  link.download = `${safeName}.csv`;
  document.body.appendChild(link);
  link.click();
  document.body.removeChild(link);
  URL.revokeObjectURL(url);
}

export default exportTable;
