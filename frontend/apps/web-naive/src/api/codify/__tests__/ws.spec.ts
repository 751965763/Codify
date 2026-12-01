import './polyfill-storage';
import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { connectTerminal, type TerminalConnection, type TerminalHandlers } from '../ws';

/**
 * 用可控的假 WebSocket 替换全局实现，便于：
 *  - 校验 connectTerminal 构造的 URL；
 *  - 模拟收到服务端 JSON 文本，验证 onOutput / onStatus / onError 分发；
 *  - 校验 send / resize 序列化的 outbound JSON。
 */
class FakeWebSocket {
  static instances: FakeWebSocket[] = [];
  static readonly OPEN = 1;
  static readonly CONNECTING = 0;
  static readonly CLOSING = 2;
  static readonly CLOSED = 3;

  url: string;
  onmessage: ((ev: { data: string }) => void) | null = null;
  onerror: (() => void) | null = null;
  onclose: (() => void) | null = null;
  readyState = FakeWebSocket.OPEN;
  sent: string[] = [];

  constructor(url: string) {
    this.url = url;
    FakeWebSocket.instances.push(this);
  }

  send(data: string) {
    this.sent.push(data);
  }

  close() {
    this.readyState = FakeWebSocket.CLOSED;
  }

  /** 测试辅助：模拟收到服务端消息 */
  emit(data: string) {
    this.onmessage?.({ data } as MessageEvent);
  }
}

const noopHandlers: TerminalHandlers = {
  onOutput() {},
  onStatus() {},
  onError() {},
  onClose() {},
};

describe('connectTerminal', () => {
  let originalWebSocket: any;

  beforeEach(() => {
    FakeWebSocket.instances = [];
    originalWebSocket = (globalThis as any).WebSocket;
    (globalThis as any).WebSocket = FakeWebSocket as any;
    (globalThis as any).location = { protocol: 'http:', host: 'example.com:5173' };
    vi.stubEnv('VITE_WS_URL', '');
  });

  afterEach(() => {
    (globalThis as any).WebSocket = originalWebSocket;
    vi.unstubAllEnvs();
  });

  it('默认基于 location 构造 ws://<host>/ws/ssh/<id>（dev 代理）', () => {
    connectTerminal(42, noopHandlers);
    const ws = FakeWebSocket.instances[0]!;
    expect(ws.url).toBe('ws://example.com:5173/ws/ssh/42');
  });

  it('VITE_WS_URL 覆盖时优先用它拼接 /ws/ssh/<id>', () => {
    vi.stubEnv('VITE_WS_URL', 'wss://shell.example.com');
    connectTerminal('7', noopHandlers);
    const ws = FakeWebSocket.instances[0]!;
    expect(ws.url).toBe('wss://shell.example.com/ws/ssh/7');
  });

  it('考试终端 URL 绑定答卷和题目', () => {
    connectTerminal(42, noopHandlers, { examSessionId: 10, examAnswerId: 20 });
    const ws = FakeWebSocket.instances[0]!;
    const url = new URL(ws.url);
    expect(url.searchParams.get('examSessionId')).toBe('10');
    expect(url.searchParams.get('answerId')).toBe('20');
  });

  it('收到 output 消息正确分发 onOutput', () => {
    const onOutput = vi.fn();
    connectTerminal(1, { ...noopHandlers, onOutput });
    FakeWebSocket.instances[0]!.emit(JSON.stringify({ type: 'output', data: 'hello\n' }));
    expect(onOutput).toHaveBeenCalledWith('hello\n');
  });

  it('收到 status 消息正确分发 onStatus', () => {
    const onStatus = vi.fn();
    connectTerminal(1, { ...noopHandlers, onStatus });
    FakeWebSocket.instances[0]!.emit(
      JSON.stringify({ type: 'status', state: 'connected', message: '已连接' }),
    );
    expect(onStatus).toHaveBeenCalledWith('connected', '已连接');
  });

  it('收到 error 消息正确分发 onError', () => {
    const onError = vi.fn();
    connectTerminal(1, { ...noopHandlers, onError });
    FakeWebSocket.instances[0]!.emit(JSON.stringify({ type: 'error', message: 'boom' }));
    expect(onError).toHaveBeenCalledWith('boom');
  });

  it('send 将用户输入序列化为 {type:"input",data}', () => {
    const conn: TerminalConnection = connectTerminal(1, noopHandlers);
    conn.send('ls\n');
    expect(FakeWebSocket.instances[0]!.sent[0]!).toBe(JSON.stringify({ type: 'input', data: 'ls\n' }));
  });

  it('resize 序列化为 {type:"resize",cols,rows}', () => {
    const conn = connectTerminal(1, noopHandlers);
    conn.resize(120, 30);
    expect(FakeWebSocket.instances[0]!.sent[0]!).toBe(
      JSON.stringify({ type: 'resize', cols: 120, rows: 30 }),
    );
  });
});
