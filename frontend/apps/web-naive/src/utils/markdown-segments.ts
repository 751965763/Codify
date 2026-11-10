/**
 * Markdown 图片分段工具：供编辑弹窗的「编辑 + 实时预览」双栏使用。
 *
 * <p>把 markdown 文本按图片语法（`![alt](url)`）切分为文本段 / 图片段，
 * 图片段在预览栏直接渲染为 <img>（而不是原始地址文本），并支持单独删除。
 */

export interface MarkdownSegment {
  type: 'image' | 'text';
  /** 原始片段：image 为完整 `![alt](url)` 串（删除时用）；text 为原始文本 */
  raw: string;
  /** image 段的图片 URL；text 段为空 */
  url?: string;
}

const IMAGE_MD_RE = /!\[[^\]]*\]\([^)\s]+\)/g;

/** 把 markdown 文本切分为 图片段 / 文本段 序列（空文本段不返回）。 */
export function splitMarkdownSegments(md?: string | null): MarkdownSegment[] {
  const source = md ?? '';
  if (!source) return [];
  const segments: MarkdownSegment[] = [];
  let lastIndex = 0;
  for (const match of source.matchAll(IMAGE_MD_RE)) {
    const index = match.index ?? 0;
    if (index > lastIndex) {
      segments.push({ type: 'text', raw: source.slice(lastIndex, index) });
    }
    // ![alt](url) → 提取 url（容忍 alt 中带括号外的常见字符）
    const raw = match[0];
    const url = raw.slice(raw.indexOf('](') + 2, -1);
    segments.push({ type: 'image', raw, url });
    lastIndex = index + raw.length;
  }
  if (lastIndex < source.length) {
    segments.push({ type: 'text', raw: source.slice(lastIndex) });
  }
  return segments;
}

/** 从 markdown 中移除第一处与 raw 相同的图片片段（预览图「删除」按钮用）。 */
export function removeImageSegment(md: string | null | undefined, raw: string): string {
  if (!md) return '';
  const index = md.indexOf(raw);
  if (index < 0) return md;
  return md.slice(0, index) + md.slice(index + raw.length);
}
