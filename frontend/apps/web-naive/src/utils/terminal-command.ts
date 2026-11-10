import type { Terminal } from '@xterm/xterm';

export interface ExtractOptions {
  promptRegex?: RegExp;
}

/**
 * 默认提示符正则：覆盖
 * - [root@localhost ~]#
 * - [user@host /var/www]$
 * - user@host ~$   (无括号)
 */
export const DEFAULT_PROMPT_RE = /^(\[[^\]]+\][#$]\s?|[\w.-]+@[\w.-]+\s[^\n#$]*[#$]\s?)/;

/**
 * 从行数组里按提示符提取命令（纯函数，可测）。
 * 遇到提示符行收上一条命令、开始新命令；其余行（命令输出）丢弃。
 */
export function extractCommandsFromLines(
  lines: string[],
  promptRegex: RegExp = DEFAULT_PROMPT_RE,
): string[] {
  const cmds: string[] = [];
  let current = '';
  for (const rawLine of lines) {
    const line = (rawLine ?? '').trimEnd();
    const m = line.match(promptRegex);
    if (m) {
      if (current) cmds.push(current.trim());
      current = line.slice(m.index! + m[0].length).trimStart();
    }
  }
  if (current) cmds.push(current.trim());
  return cmds.filter((c) => c.length > 0);
}

/** 从 xterm Terminal 当前 buffer 提取命令 */
export function extractTerminalCommands(
  term: Terminal,
  options?: ExtractOptions,
): string[] {
  const buf = term.buffer.active;
  const lines: string[] = [];
  for (let i = 0; i < buf.length; i++) {
    const line = buf.getLine(i)?.translateToString(true).trimEnd();
    if (line != null) lines.push(line);
  }
  const re = options?.promptRegex ?? DEFAULT_PROMPT_RE;
  return extractCommandsFromLines(lines, re);
}

/** 终端会话记录单条上限（字符数），与后端 MAX_TRANSCRIPT_CHARS 对齐 */
export const MAX_TRANSCRIPT_CHARS = 300_000;

/**
 * 提取终端会话记录全文（命令 + 运行输出，V12）。
 *
 * <p>直接拼接 xterm buffer 全部行（纯文本，已剥 ANSI 渲染属性），
 * 不解析提示符边界——批阅场景要的是学生"所见"的完整终端回显。
 * 超过 {@link MAX_TRANSCRIPT_CHARS} 时保留尾部（最近的操作更有批阅价值）。
 */
export function extractTerminalTranscript(term: Terminal): string {
  const buf = term.buffer.active;
  const lines: string[] = [];
  for (let i = 0; i < buf.length; i++) {
    const line = buf.getLine(i)?.translateToString(true);
    if (line != null) lines.push(line);
  }
  // 去掉首尾空行，保留中间内容
  while (lines.length > 0 && lines[0]!.trim() === '') lines.shift();
  while (lines.length > 0 && lines.at(-1)?.trim() === '') lines.pop();
  let text = lines.join('\n');
  if (text.length > MAX_TRANSCRIPT_CHARS) {
    text = `...(前段已截断，仅保留最近 ${MAX_TRANSCRIPT_CHARS} 字符)\n${text.slice(-MAX_TRANSCRIPT_CHARS)}`;
  }
  return text;
}
