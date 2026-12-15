/**
 * Markdown 渲染工具：教师端编辑（作业说明等）与学生端阅读共用。
 *
 * <p>marked 只负责把 Markdown 转成 HTML，不做净化；作业说明会渲染到学生端页面，
 * 因此这里用白名单做一次净化：丢弃可执行标签（script/iframe/svg 等）与事件属性，
 * 只保留排版需要的标签与安全链接协议。</p>
 */
import { marked } from 'marked';

marked.setOptions({ breaks: true, gfm: true });

/** 允许保留的排版标签 */
const ALLOWED_TAGS = new Set([
  'a',
  'blockquote',
  'br',
  'code',
  'del',
  'em',
  'h1',
  'h2',
  'h3',
  'h4',
  'h5',
  'h6',
  'hr',
  'img',
  'li',
  'ol',
  'p',
  'pre',
  'span',
  'strong',
  'table',
  'tbody',
  'td',
  'th',
  'thead',
  'tr',
  'ul',
]);

/** 连同内容一起丢弃的标签（可执行或可外链资源） */
const DROPPED_TAGS = new Set([
  'button',
  'embed',
  'form',
  'iframe',
  'input',
  'link',
  'math',
  'meta',
  'object',
  'script',
  'select',
  'style',
  'svg',
  'textarea',
]);

/** 标签允许保留的属性；未列出的属性一律剥离 */
const ALLOWED_ATTRS: Record<string, string[]> = {
  a: ['href', 'rel', 'target', 'title'],
  code: ['class'],
  img: ['alt', 'height', 'src', 'title', 'width'],
  ol: ['start'],
  td: ['align', 'colspan', 'rowspan'],
  th: ['align', 'colspan', 'rowspan'],
};

const SAFE_URL = /^(?:https?:\/\/|mailto:|\/|\.\/|\.\.\/|#)/i;

/** 链接与图片地址白名单：拒绝 javascript:、data: 等可执行协议 */
function safeUrl(value: null | string | undefined): boolean {
  if (!value) return false;
  return SAFE_URL.test(value.trim());
}

function cleanAttributes(el: Element) {
  const tag = el.tagName.toLowerCase();
  const allowed = ALLOWED_ATTRS[tag] ?? [];
  for (const attr of Array.from(el.attributes)) {
    const name = attr.name.toLowerCase();
    if (!allowed.includes(name)) {
      el.removeAttribute(attr.name);
      continue;
    }
    if ((name === 'href' || name === 'src') && !safeUrl(attr.value)) {
      el.removeAttribute(attr.name);
    }
  }
  // 外链一律新窗口打开且不传递 opener
  if (tag === 'a' && el.getAttribute('href')) {
    el.setAttribute('target', '_blank');
    el.setAttribute('rel', 'noopener noreferrer');
  }
}

function cleanChildren(node: Element) {
  for (const child of Array.from(node.children)) {
    const tag = child.tagName.toLowerCase();
    if (DROPPED_TAGS.has(tag)) {
      child.remove();
      continue;
    }
    if (!ALLOWED_TAGS.has(tag)) {
      // 不在白名单的容器：保留其子内容，拆掉标签本身
      cleanChildren(child);
      const parent = child.parentNode;
      if (parent) {
        while (child.firstChild) parent.insertBefore(child.firstChild, child);
      }
      child.remove();
      continue;
    }
    cleanAttributes(child);
    cleanChildren(child);
  }
}

/** 白名单净化 HTML 片段 */
export function sanitizeHtml(html: string): string {
  if (typeof DOMParser === 'undefined') return '';
  const doc = new DOMParser().parseFromString(`<body>${html}</body>`, 'text/html');
  cleanChildren(doc.body);
  return doc.body.innerHTML;
}

/** Markdown → 可安全插入页面的 HTML */
export function renderMarkdown(source?: null | string): string {
  const text = (source ?? '').trim();
  if (!text) return '';
  return sanitizeHtml(marked.parse(text, { async: false }) as string);
}

const IMAGE_MD_RE = /!\[[^\]]*\]\([^)\s]+\)/g;

/** 说明里的图片张数（编辑区提示用） */
export function countMarkdownImages(source?: null | string): number {
  return (source ?? '').match(IMAGE_MD_RE)?.length ?? 0;
}

/**
 * 列表卡片用的纯文本摘要：去掉图片、链接目标与各类标记符号，
 * 避免卡片上出现 `![xxx](/uploads/..)` 这类原始语法。
 */
export function markdownExcerpt(source?: null | string, maxLength = 120): string {
  const text = (source ?? '')
    .replace(/```[\s\S]*?```/g, ' ')
    .replace(IMAGE_MD_RE, ' ')
    .replace(/!\[([^\]]*)\]\([^)]*\)/g, ' ')
    .replace(/\[([^\]]*)\]\([^)]*\)/g, '$1')
    .replace(/^\s{0,3}#{1,6}\s+/gm, '')
    .replace(/^\s{0,3}>\s?/gm, '')
    .replace(/^\s*[-*+]\s+/gm, '')
    .replace(/^\s*\d+\.\s+/gm, '')
    .replace(/[*_`~]/g, '')
    .replace(/\s+/g, ' ')
    .trim();
  return text.length > maxLength ? `${text.slice(0, maxLength)}…` : text;
}
