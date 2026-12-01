/// <reference types="vite/client" />

import { useAccessStore } from '@vben/stores';

declare global {
  interface ImportMetaEnv {
    /** 可选：覆盖 WebSocket 连接基地址（如 wss://example.com） */
    readonly VITE_WS_URL?: string;
  }
}

export {};

/** 终端连接状态 */
export type TerminalState = 'connecting' | 'connected' | 'disconnected' | 'error';

/** 服务端推送消息处理回调 */
export interface TerminalHandlers {
  /** 远端输出文本 */
  onOutput: (data: string) => void;
  /** 状态变更 */
  onStatus: (state: TerminalState, message?: string) => void;
  /** 错误 */
  onError: (message: string) => void;
  /** 连接关闭 */
  onClose: () => void;
}

/** 返回的可控连接对象 */
export interface TerminalConnection {
  /** 发送用户输入 */
  send: (data: string) => void;
  /** 终端尺寸变更 */
  resize: (cols: number, rows: number) => void;
  /** 主动关闭 */
  close: () => void;
}

/** ad-hoc 手动连接的内联凭据（随首条 connect 消息发送） */
export interface ConnectionRequest {
  host: string;
  port: number;
  username: string;
  authType: 'PASSWORD' | 'KEY';
  password?: string;
  privateKey?: string;
  passphrase?: string;
}

interface ServerMessage {
  type: 'status' | 'output' | 'error' | string;
  state?: TerminalState;
  message?: string;
  data?: string;
}

/** 公共：构造 WebSocket 地址（优先 VITE_WS_URL，否则基于当前页协议与域名） */
function buildWsUrl(path: string, context?: { examSessionId?: number; examAnswerId?: number }): string {
  const proto = location.protocol === 'https:' ? 'wss://' : 'ws://';
  const base = import.meta.env.VITE_WS_URL || `${proto}${location.host}`;
  let token = '';
  try {
    token = useAccessStore().accessToken ?? '';
  } catch {
    token = '';
  }
  const params = new URLSearchParams();
  if (token) params.set('token', token);
  if (context?.examSessionId != null) params.set('examSessionId', String(context.examSessionId));
  if (context?.examAnswerId != null) params.set('answerId', String(context.examAnswerId));
  const query = params.size > 0 ? `?${params.toString()}` : '';
  return `${base}${path}${query}`;
}

/** 公共：绑定 WebSocket 收发逻辑，返回可控连接对象 */
function bindConnection(
  ws: WebSocket,
  handlers: TerminalHandlers,
  sendType = 'input',
): TerminalConnection {
  ws.onmessage = (event: MessageEvent) => {
    try {
      const msg = JSON.parse(event.data as string) as ServerMessage;
      if (msg.type === 'output' && msg.data != null) {
        handlers.onOutput(msg.data);
      } else if (msg.type === 'status' && msg.state) {
        handlers.onStatus(msg.state, msg.message);
      } else if (msg.type === 'error') {
        handlers.onError(msg.message ?? '未知错误');
        handlers.onStatus('error', msg.message);
      }
    } catch {
      // 忽略无法解析的消息
    }
  };

  ws.onerror = () => {
    handlers.onError('WebSocket 连接错误');
    handlers.onStatus('error', 'WebSocket 连接错误');
  };

  ws.onclose = () => {
    handlers.onClose();
    handlers.onStatus('disconnected', '连接已关闭');
  };

  return {
    send: (data: string) => {
      if (ws.readyState === WebSocket.OPEN) {
        ws.send(JSON.stringify({ type: sendType, data }));
      }
    },
    resize: (cols: number, rows: number) => {
      if (ws.readyState === WebSocket.OPEN) {
        ws.send(JSON.stringify({ type: 'resize', cols, rows }));
      }
    },
    close: () => {
      if (ws.readyState === WebSocket.OPEN || ws.readyState === WebSocket.CONNECTING) {
        ws.close();
      }
    },
  };
}

/**
 * 连接 SSH 终端 WebSocket（基于已有主机记录）。
 *
 * <p>路径为 {@code /ws/ssh/{hostId}}，开发环境下由 Vite 代理转发到后端
 * {@code ws://localhost:8080/ws/ssh/{hostId}}（保留 /ws 前缀）。
 *
 * @param hostId 主机 ID
 * @param handlers 消息处理回调
 */
export function connectTerminal(
  hostId: number | string,
  handlers: TerminalHandlers,
  context?: { examSessionId?: number; examAnswerId?: number },
): TerminalConnection {
  const url = buildWsUrl(`/ws/ssh/${hostId}`, context);
  const ws = new WebSocket(url);
  return bindConnection(ws, handlers);
}

/**
 * 连接 SSH 终端 WebSocket（手动 ad-hoc 模式，无需预置主机记录）。
 *
 * <p>路径为 {@code /ws/ssh/adhoc}，连接建立后<b>立即</b>发送首条
 * {@code {type:'connect', ...ConnectionRequest}} 消息，携带内联凭据；
 * 后续收发逻辑与 {@link connectTerminal} 一致。
 *
 * @param params 内联连接凭据
 * @param handlers 消息处理回调
 */
export function connectTerminalAdhoc(
  params: ConnectionRequest,
  handlers: TerminalHandlers,
): TerminalConnection {
  const url = buildWsUrl('/ws/ssh/adhoc');
  const ws = new WebSocket(url);
  ws.onopen = () => {
    // 握手成功后立即发送 connect 消息，触发后端 SshSessionManager.connectInline
    if (ws.readyState === WebSocket.OPEN) {
      ws.send(JSON.stringify({ type: 'connect', ...params }));
    }
  };
  return bindConnection(ws, handlers);
}
