import { defineStore } from 'pinia';
import { computed, ref, watch } from 'vue';

/** localStorage 持久化 key */
const STORAGE_KEY = 'shellforge-terminal-settings';

/** 终端背景色默认值（hex） */
export const DEFAULT_BACKGROUND = '#1e1e1e';
/** 终端透明度默认值（0-100，100=不透明） */
export const DEFAULT_OPACITY = 100;
/** 终端字体默认值（等宽字体栈） */
export const DEFAULT_FONT_FAMILY =
  "'Cascadia Code', 'Fira Code', Consolas, 'Courier New', monospace";
/** 终端字体大小默认值 */
export const DEFAULT_FONT_SIZE = 14;

/** 可选的等宽字体列表（供设置页下拉） */
export const FONT_OPTIONS = [
  {
    label: 'Cascadia Code',
    value: "'Cascadia Code', 'Fira Code', Consolas, 'Courier New', monospace",
  },
  {
    label: 'Fira Code',
    value: "'Fira Code', Consolas, 'Courier New', monospace",
  },
  {
    label: 'JetBrains Mono',
    value: "'JetBrains Mono', Consolas, 'Courier New', monospace",
  },
  {
    label: 'Consolas',
    value: "Consolas, 'Courier New', monospace",
  },
  {
    label: 'Menlo',
    value: "Menlo, Monaco, 'Courier New', monospace",
  },
  {
    label: 'Source Code Pro',
    value: "'Source Code Pro', Consolas, 'Courier New', monospace",
  },
  {
    label: 'Courier New',
    value: "'Courier New', monospace",
  },
  {
    label: '系统默认等宽',
    value: 'monospace',
  },
];

/** 可序列化的设置项结构 */
interface TerminalSettingsPayload {
  background: string;
  opacity: number;
  fontFamily: string;
  fontSize: number;
}

/**
 * 解析 hex 颜色（支持 #rgb / #rrggbb），返回 [r, g, b]。
 * 无法解析时回退到 {@link DEFAULT_BACKGROUND}。
 */
function parseHexToRgb(hex: string): [number, number, number] {
  if (typeof hex !== 'string') {
    return parseHexToRgb(DEFAULT_BACKGROUND);
  }
  let h = hex.trim().replace(/^#/, '');
  if (h.length === 3) {
    h = h
      .split('')
      .map((c) => c + c)
      .join('');
  }
  if (h.length !== 6 || /[^0-9a-fA-F]/.test(h)) {
    return parseHexToRgb(DEFAULT_BACKGROUND);
  }
  return [
    parseInt(h.slice(0, 2), 16),
    parseInt(h.slice(2, 4), 16),
    parseInt(h.slice(4, 6), 16),
  ];
}

/** 单字节转两位十六进制 */
function toHex2(n: number): string {
  return Math.max(0, Math.min(255, Math.round(n))).toString(16).padStart(2, '0');
}

/** 从 localStorage 读取并做异常兜底（解析失败 / 字段非法均回退默认） */
function loadFromStorage(): TerminalSettingsPayload {
  const fallback: TerminalSettingsPayload = {
    background: DEFAULT_BACKGROUND,
    opacity: DEFAULT_OPACITY,
    fontFamily: DEFAULT_FONT_FAMILY,
    fontSize: DEFAULT_FONT_SIZE,
  };
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) {
      return fallback;
    }
    const parsed = JSON.parse(raw) as Partial<TerminalSettingsPayload>;
    return {
      background:
        typeof parsed.background === 'string' && parsed.background.trim() !== ''
          ? parsed.background
          : fallback.background,
      opacity:
        typeof parsed.opacity === 'number' &&
        parsed.opacity >= 0 &&
        parsed.opacity <= 100
          ? parsed.opacity
          : fallback.opacity,
      fontFamily:
        typeof parsed.fontFamily === 'string' && parsed.fontFamily.trim() !== ''
          ? parsed.fontFamily
          : fallback.fontFamily,
      fontSize:
        typeof parsed.fontSize === 'number' &&
        parsed.fontSize >= 8 &&
        parsed.fontSize <= 32
          ? parsed.fontSize
          : fallback.fontSize,
    };
  } catch {
    // localStorage 不可用 / JSON 解析失败：回退默认，不阻断页面
    return fallback;
  }
}

/**
 * 终端外观设置 Store（背景色 / 透明度 / 字体 / 字号）。
 *
 * <p>所有变更通过 {@link watch} 自动持久化到 localStorage；初始化时读取已有配置，
 * 保证刷新后终端外观保持一致。xterm 通过 {@link xtermBackground} 获取可用的背景色值。
 */
export const useTerminalSettingsStore = defineStore(
  'shellforge-terminal-settings',
  () => {
    const initial = loadFromStorage();

    const background = ref<string>(initial.background);
    const opacity = ref<number>(initial.opacity);
    const fontFamily = ref<string>(initial.fontFamily);
    const fontSize = ref<number>(initial.fontSize);

    /** 将当前设置写入 localStorage（异常兜底） */
    function save() {
      try {
        const payload: TerminalSettingsPayload = {
          background: background.value,
          opacity: opacity.value,
          fontFamily: fontFamily.value,
          fontSize: fontSize.value,
        };
        localStorage.setItem(STORAGE_KEY, JSON.stringify(payload));
      } catch {
        // 隐私模式 / 容量超限：静默忽略，不影响当前会话
      }
    }

    /** 恢复默认设置并持久化 */
    function reset() {
      background.value = DEFAULT_BACKGROUND;
      opacity.value = DEFAULT_OPACITY;
      fontFamily.value = DEFAULT_FONT_FAMILY;
      fontSize.value = DEFAULT_FONT_SIZE;
      save();
    }

    /**
     * 批量应用设置（供设置抽屉「确定」按钮调用）。
     * 一次性写入所有字段，触发响应式更新使终端实时生效。
     */
    function applySettings(payload: TerminalSettingsPayload) {
      background.value = payload.background;
      opacity.value = payload.opacity;
      fontFamily.value = payload.fontFamily;
      fontSize.value = payload.fontSize;
      save();
    }

    /**
     * xterm 可用的背景色：opacity=100 返回纯 hex；否则返回 rgba(r,g,b,a)。
     * 配合 Terminal 的 {@code allowTransparency: true} 实现半透明终端背景。
     */
    const xtermBackground = computed<string>(() => {
      const [r, g, b] = parseHexToRgb(background.value);
      if (opacity.value >= 100) {
        return `#${toHex2(r)}${toHex2(g)}${toHex2(b)}`;
      }
      const alpha = Math.max(0, Math.min(1, opacity.value / 100));
      return `rgba(${r}, ${g}, ${b}, ${Number(alpha.toFixed(2))})`;
    });

    /** 任意字段变更即持久化（基本类型为值类型，无需 deep） */
    watch([background, opacity, fontFamily, fontSize], () => save());

    return {
      background,
      opacity,
      fontFamily,
      fontSize,
      fontOptions: FONT_OPTIONS,
      xtermBackground,
      save,
      reset,
      applySettings,
    };
  },
);
