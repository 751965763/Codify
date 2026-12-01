<script setup lang="ts">
defineOptions({ name: 'TerminalPane' });
import { onBeforeUnmount, onMounted, ref, watch } from 'vue';
import { Terminal } from '@xterm/xterm';
import { FitAddon } from '@xterm/addon-fit';
import '@xterm/xterm/css/xterm.css';
import { useMessage } from 'naive-ui';
import {
  connectTerminal,
  connectTerminalAdhoc,
  type TerminalConnection,
  type TerminalHandlers,
  type TerminalState,
} from '#/api/codify/ws';
import { useTerminalManagerStore, type TerminalTab } from '#/store/terminal-manager';
import { useTerminalSettingsStore } from '#/store/terminal-settings';
import { extractTerminalTranscript } from '#/utils/terminal-command';

const props = defineProps<{ tab: TerminalTab }>();

const message = useMessage();
const terminalManager = useTerminalManagerStore();
const settings = useTerminalSettingsStore();

const termContainer = ref<HTMLDivElement | null>(null);

let term: Terminal | null = null;
let fitAddon: FitAddon | null = null;
let conn: TerminalConnection | null = null;
let resizeObserver: ResizeObserver | null = null;

const statusType: Record<
  TerminalState,
  'warning' | 'success' | 'default' | 'error'
> = {
  connecting: 'warning',
  connected: 'success',
  disconnected: 'default',
  error: 'error',
};

function statusText(state: TerminalState): string {
  return state === 'connecting'
    ? '连接中...'
    : state === 'connected'
      ? '已连接'
      : state === 'disconnected'
        ? '已断开'
        : '错误';
}

/** 窗口尺寸变化（含窗口缩放）时重新 fit 并把新尺寸告知对端 */
function onResize() {
  if (!term || !fitAddon || !termContainer.value) {
    return;
  }
  // 容器处于隐藏态（如切到「设置」标签 display:none）时跳过，
  // 避免把 xterm 适配到 0 尺寸；切回可见时由 ResizeObserver 重新 fit
  if (termContainer.value.offsetParent === null) {
    return;
  }
  fitAddon.fit();
  conn?.resize(term.cols, term.rows);
}

// ===================== 连接健壮性：错误必须上屏 =====================
// 原实现仅在 store 里 console，用户看到「连接中…」或「错误」却无任何提示，
// 误以为「终端不能连接」。此处通过 useMessage 把失败原因直接展示给用户。
const handlers: TerminalHandlers = {
  onOutput: (data: string) => term?.write(data),
  onStatus: (state: TerminalState, _msg?: string) => {
    terminalManager.setStatus(props.tab.key, state);
    if (state === 'connected') {
      message.success(`终端已连接：${props.tab.title}`);
    } else if (state === 'disconnected') {
      message.warning(`终端连接已断开：${props.tab.title}`);
    }
    // error 状态统一由 onError 上屏，这里不再重复提示
  },
  onError: (msg: string) => {
    terminalManager.setStatus(props.tab.key, 'error');
    message.error(`终端连接失败：${msg || '未知错误'}`);
  },
  onClose: () => {
    terminalManager.setStatus(props.tab.key, 'disconnected');
  },
};

function connect() {
  if (props.tab.mode === 'host' && props.tab.hostId != null) {
    conn = connectTerminal(props.tab.hostId, handlers, {
      examSessionId: props.tab.examSessionId,
      examAnswerId: props.tab.examAnswerId,
    });
  } else if (props.tab.mode === 'adhoc' && props.tab.adhocParams) {
    conn = connectTerminalAdhoc(props.tab.adhocParams, handlers);
  } else {
    terminalManager.setStatus(props.tab.key, 'error');
    message.error('终端连接参数缺失（未知模式或未提供凭据）');
    return;
  }
  // 将连接对象回写到 store，供 sendToActive 使用
  props.tab.conn = conn ?? undefined;
}

onMounted(() => {
  // 创建 Terminal 时应用外观设置（背景色 / 透明度 / 字体 / 字号）
  term = new Terminal({
    cursorBlink: true,
    fontSize: settings.fontSize,
    fontFamily: settings.fontFamily,
    allowTransparency: true,
    theme: { background: settings.xtermBackground },
  });
  fitAddon = new FitAddon();
  term.loadAddon(fitAddon);
  if (termContainer.value) {
    term.open(termContainer.value);
  }
  // 首次 fit：布局稳定前容器尺寸可能为 0，先 fit 一次
  fitAddon.fit();
  // 关键：requestAnimationFrame 再 fit 一次，确保容器已有非零尺寸（防初始压扁）
  requestAnimationFrame(() => fitAddon?.fit());

  // 延迟 fit：n-tabs 首次渲染（v-if 从 false→true）时容器可能仍为 0 高度，
  // 额外的 setTimeout 确保布局完全稳定后再 fit
  setTimeout(() => {
    if (termContainer.value && termContainer.value.offsetParent !== null) {
      fitAddon?.fit();
      if (term && conn) {
        conn.resize(term.cols, term.rows);
      }
    }
  }, 200);

  // 容器尺寸变化（含切回可见、窗口缩放）时自动重新 fit，
  // 解决「切到设置改字号后再切回终端」因 display:none 期间被 fit 到 0 而压扁的问题
  if (termContainer.value && typeof ResizeObserver !== 'undefined') {
    resizeObserver = new ResizeObserver(() => {
      if (termContainer.value && termContainer.value.offsetParent !== null) {
        fitAddon?.fit();
        if (term && conn) {
          conn.resize(term.cols, term.rows);
        }
      }
    });
    resizeObserver.observe(termContainer.value);
  }

  // 将 xterm 实例回写到 store，供 sendToActive 使用
  props.tab.term = term;

  connect();

  // 用户输入 -> 经 WS 发送到远端
  term.onData((data) => {
    conn?.send(data);
  });

  window.addEventListener('resize', onResize);
});

// ===================== 响应式：外观设置变更实时生效 =====================
watch(
  () => settings.fontSize,
  (size) => {
    if (term) {
      term.options.fontSize = size;
    }
    if (termContainer.value?.offsetParent === null) {
      return;
    }
    requestAnimationFrame(() => fitAddon?.fit());
  },
);

watch(
  () => settings.fontFamily,
  (family) => {
    if (term) {
      term.options.fontFamily = family;
    }
    if (termContainer.value?.offsetParent === null) {
      return;
    }
    requestAnimationFrame(() => fitAddon?.fit());
  },
);

watch(
  () => settings.xtermBackground,
  (bg) => {
    if (term) {
      term.options.theme = { background: bg };
    }
  },
);

onBeforeUnmount(() => {
  window.removeEventListener('resize', onResize);
  resizeObserver?.disconnect();
  resizeObserver = null;
  // V12：释放 xterm 前抓终端会话快照（兜底非 closeTab 的卸载路径；closeTab 路径已抓，重复抓幂等）
  if (props.tab.hostId != null && term) {
    try {
      terminalManager.saveTranscriptForHost(
        props.tab.hostId,
        extractTerminalTranscript(term),
      );
    } catch {
      // 终端已被 closeTab 释放，忽略
    }
  }
  conn?.close();
  term?.dispose();
  term = null;
  fitAddon = null;
  conn = null;
});
</script>

<template>
  <div class="flex h-full flex-col bg-[#1e1e1e]">
    <div class="flex items-center gap-2 border-b border-gray-700/50 px-3 py-1 bg-[#252526]">
      <n-tag :type="statusType[props.tab.status]" size="small" round>
        {{ statusText(props.tab.status) }}
      </n-tag>
      <span class="text-xs text-gray-400">{{ props.tab.title }}</span>
    </div>
    <!-- 容器背景随设置动态变化：透明时 xterm 画布透出该背景 -->
    <div
      ref="termContainer"
      class="flex-1 overflow-hidden"
      :style="{ background: settings.xtermBackground, minHeight: '300px' }"
    ></div>
  </div>
</template>
