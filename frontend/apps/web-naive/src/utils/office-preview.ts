/**
 * 办公文档前端预览（零服务端转换）。
 *
 * <p>附件预览不依赖任何服务端转换服务，全部在浏览器内完成：
 * <ul>
 *   <li>xlsx / xls：SheetJS 解析成 HTML 表格，按工作表分页</li>
 *   <li>pptx：JSZip 解包 ppt/slides/*.xml，提取段落文字与内嵌图片</li>
 *   <li>doc / ppt：OLE 复合文档（CFB）文本级抽取，只保证文字可读</li>
 * </ul>
 *
 * <p>docx 仍由 docx-preview 负责，PDF / 图片 / Markdown / 文本走原有链路。
 * 旧版二进制格式（doc / ppt）无法在浏览器内还原排版，页面会明确提示以原件为准。
 */

/** 单个工作表的渲染结果 */
export interface SheetRender {
  /** 工作表名 */
  name: string;
  /** sheet_to_html 产出的表格 HTML（单元格文本已转义） */
  html: string;
  /** 是否有内容（空表不占标签页） */
  empty: boolean;
}

/** 单页幻灯片的渲染结果 */
export interface SlideRender {
  /** 幻灯片序号，从 1 开始 */
  index: number;
  /** 段落文本（已去掉空段） */
  paragraphs: string[];
  /** 内嵌图片的 object URL */
  images: string[];
}

function readUint32LE(data: Uint8Array, offset: number): number {
  if (offset + 4 > data.length) return 0;
  return (
    (data[offset] ?? 0) +
    ((data[offset + 1] ?? 0) << 8) +
    ((data[offset + 2] ?? 0) << 16) +
    ((data[offset + 3] ?? 0) << 24)
  ) >>> 0;
}

function decode(bytes: Uint8Array, encoding: string): string {
  try {
    return new TextDecoder(encoding).decode(bytes);
  } catch {
    return '';
  }
}

/** 清理控制字符，保留换行与制表符 */
function cleanText(raw: string): string {
  return raw
    // eslint-disable-next-line no-control-regex
    .replace(/[\u0000-\u0008\u000B\u000C\u000E-\u001F\uFFFE\uFFFF]/g, '')
    .replace(/\r\n?/g, '\n')
    .replace(/\n{3,}/g, '\n\n')
    .trim();
}

/**
 * 判断一段文本「像不像人读的内容」。
 *
 * 旧版 Office 的二进制流里混着大量结构数据，解码结果常常是乱码。
 * 用可打印字符占比 + CJK 占比打分，分数低的片段直接丢弃。
 */
function readableScore(text: string): number {
  if (!text) return 0;
  let good = 0;
  let cjk = 0;
  for (const ch of text) {
    const code = ch.codePointAt(0) ?? 0;
    if (code >= 0x4e && code <= 0x9fff) {
      cjk += 1;
      good += 1;
    } else if (code >= 0x20 && code < 0x7f) {
      good += 1;
    } else if (code >= 0xa0 && code <= 0x24f) {
      good += 1;
    }
  }
  const ratio = good / text.length;
  return ratio > 0.6 ? ratio + (cjk > 0 ? 0.5 : 0) : 0;
}

/**
 * xlsx / xls → 每个工作表一张 HTML 表格。
 *
 * SheetJS 的 sheet_to_html 会转义单元格文本，渲染时用 v-html 不会引入脚本。
 */
export async function renderSpreadsheet(blob: Blob): Promise<SheetRender[]> {
  const XLSX = await import('xlsx');
  const buffer = await blob.arrayBuffer();
  const workbook = XLSX.read(buffer, { type: 'array', cellDates: true });
  return workbook.SheetNames.map((name) => {
    const sheet = workbook.Sheets[name];
    const html = sheet
      ? (XLSX.utils.sheet_to_html(sheet, { header: '', footer: '' }) ?? '')
      : '';
    const empty = !/<t[dh][\s>]/i.test(html);
    return { name, html, empty };
  });
}

/** 把 zip 内的相对路径（可能含 ..）解析成包内绝对路径 */
function resolveZipPath(baseDir: string, target: string): string {
  if (target.startsWith('/')) return target.slice(1);
  const out: string[] = [];
  for (const part of `${baseDir}${target}`.split('/')) {
    if (part === '' || part === '.') continue;
    if (part === '..') out.pop();
    else out.push(part);
  }
  return out.join('/');
}

/**
 * pptx → 每页幻灯片的段落文字 + 内嵌图片。
 *
 * 只读 ppt/slides/slideN.xml 里的 <a:t> 文本与 rels 指向的 ppt/media 图片，
 * 不还原动画、母版与 SmartArt，页面会提示以原件为准。
 */
export async function renderSlides(blob: Blob): Promise<SlideRender[]> {
  const JSZip = (await import('jszip')).default;
  const zip = await JSZip.loadAsync(await blob.arrayBuffer());
  const parser = new DOMParser();

  const slideNames = Object.keys(zip.files)
    .filter((name) => /^ppt\/slides\/slide\d+\.xml$/.test(name))
    .sort((a, b) => {
      const na = Number(a.match(/slide(\d+)\.xml/)?.[1] ?? 0);
      const nb = Number(b.match(/slide(\d+)\.xml/)?.[1] ?? 0);
      return na - nb;
    });

  const slides: SlideRender[] = [];
  for (const name of slideNames) {
    const file = zip.file(name);
    if (!file) continue;
    const xml = await file.async('string');
    const doc = parser.parseFromString(xml, 'application/xml');
    const paragraphs = [...doc.getElementsByTagName('a:p')]
      .map((p) =>
        [...p.getElementsByTagName('a:t')]
          .map((t) => t.textContent ?? '')
          .join('')
          .trim(),
      )
      .filter((text) => text.length > 0);

    const images: string[] = [];
    const relsName = name.replace('ppt/slides/', 'ppt/slides/_rels/') + '.rels';
    const relsFile = zip.file(relsName);
    if (relsFile) {
      const relsDoc = parser.parseFromString(
        await relsFile.async('string'),
        'application/xml',
      );
      for (const rel of [...relsDoc.getElementsByTagName('Relationship')]) {
        const type = rel.getAttribute('Type') ?? '';
        if (!type.endsWith('/image')) continue;
        const target = rel.getAttribute('Target') ?? '';
        const media = zip.file(resolveZipPath('ppt/slides/', target));
        if (!media) continue;
        images.push(URL.createObjectURL(await media.async('blob')));
      }
    }

    slides.push({
      index: slides.length + 1,
      paragraphs,
      images,
    });
  }
  return slides;
}

/** 在 CFB 里按大小写不敏感的名字找流 */
function findCfbEntry(
  cfb: { FileIndex?: { name?: string; content?: unknown }[] },
  streamName: string,
): Uint8Array | null {
  for (const entry of cfb.FileIndex ?? []) {
    if ((entry.name ?? '').toLowerCase() === streamName.toLowerCase()) {
      const content = entry.content;
      if (content instanceof Uint8Array) return content;
    }
  }
  return null;
}

/** 遍历 PowerPoint Document 记录树，收集 TextCharsAtom / TextBytesAtom */
function collectPptText(
  data: Uint8Array,
  start: number,
  end: number,
  out: string[],
  depth = 0,
): void {
  if (depth > 16) return;
  let pointer = start;
  while (pointer + 8 <= end) {
    const version = (data[pointer] ?? 0) & 0x0f;
    const type = (data[pointer + 2] ?? 0) | ((data[pointer + 3] ?? 0) << 8);
    const length = readUint32LE(data, pointer + 4);
    const bodyStart = pointer + 8;
    const bodyEnd = Math.min(bodyStart + length, end);
    if (version === 0x0f) {
      // 容器记录：继续向内遍历
      collectPptText(data, bodyStart, bodyEnd, out, depth + 1);
    } else if (type === 0x0fa0) {
      out.push(decode(data.subarray(bodyStart, bodyEnd), 'utf-16le'));
    } else if (type === 0x0fa8) {
      out.push(decode(data.subarray(bodyStart, bodyEnd), 'latin1'));
    }
    if (length === 0 && type === 0) break;
    pointer = bodyStart + length;
  }
}

/**
 * doc / ppt（旧版 OLE 二进制）→ 纯文本。
 *
 * .doc 读 WordDocument 流：优先按 FIB 的 fcMin/ccpText 取正文，
 * 取不到再退回整流扫描；.ppt 解析 PowerPoint Document 里的文本记录。
 * 两者都只保证文字可读，排版、图片、表格一律丢失。
 */
export async function extractLegacyText(
  blob: Blob,
  extension: string,
): Promise<string> {
  const XLSX = await import('xlsx');
  const bytes = new Uint8Array(await blob.arrayBuffer());
  const cfb = XLSX.CFB.read(bytes, { type: 'array' }) as unknown as {
    FileIndex?: { name?: string; content?: unknown }[];
  };

  if (extension === 'ppt') {
    const stream = findCfbEntry(cfb, 'PowerPoint Document');
    if (!stream) return '';
    const parts: string[] = [];
    collectPptText(stream, 0, stream.length, parts);
    return cleanText(parts.join('\n'));
  }

  const stream = findCfbEntry(cfb, 'WordDocument');
  if (!stream) return '';

  const candidates: string[] = [];
  const fcMin = readUint32LE(stream, 0x1c);
  const ccpText = readUint32LE(stream, 0x34);
  if (ccpText > 0 && fcMin + ccpText <= stream.length) {
    const body = stream.subarray(fcMin, fcMin + ccpText);
    candidates.push(decode(body, 'utf-16le'));
    candidates.push(decode(body, 'latin1'));
  }
  // 兜底：整流按两种编码各扫一遍
  candidates.push(decode(stream, 'utf-16le'));
  candidates.push(decode(stream, 'latin1'));

  let best = '';
  let bestScore = 0;
  for (const raw of candidates) {
    const text = cleanText(raw);
    const score = readableScore(text) * Math.log2(text.length + 1);
    if (score > bestScore) {
      best = text;
      bestScore = score;
    }
  }
  return best;
}
