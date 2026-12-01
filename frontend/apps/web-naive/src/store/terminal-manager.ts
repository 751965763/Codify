import { defineStore } from 'pinia';
import { ref } from 'vue';
// Message: use global fallback (Pinia stores cannot use useMessage hook)
const msg = {
  warning: (m: string) => console.warn(m),
  success: (m: string) => console.log(m),
  error: (m: string) => console.error(m),
};
import type { Terminal } from '@xterm/xterm';
import type {
  ConnectionRequest,
  TerminalConnection,
  TerminalState,
} from '#/api/codify/ws';
import { extractTerminalTranscript } from '#/utils/terminal-command';

/** 终端标签模式：host=基于已有主机记录；adhoc=手动内联凭据连接 */
export type TerminalMode = 'host' | 'adhoc';

/** 单个终端标签页 */
export interface TerminalTab {
  /** 唯一 key */
  key: string;
  /** 标签标题 */
  title: string;
  /** host 模式下的主机 ID */
  hostId?: number;
  /** 考试终端绑定的答卷与题目 */
  examSessionId?: number;
  examAnswerId?: number;
  /** adhoc 模式下的连接参数 */
  adhocParams?: ConnectionRequest;
  /** 连接模式 */
  mode: TerminalMode;
  /** 当前连接状态 */
  status: TerminalState;
  /** WS 连接对象（由 TerminalPane 在挂载时写入） */
  conn?: TerminalConnection;
  /** xterm 实例（由 TerminalPane 在挂载时写入） */
  term?: Terminal;
}

let tabSeq = 0;

/** 生成唯一的标签页 key */
function nextKey(): string {
  tabSeq += 1;
  return `tab-${Date.now()}-${tabSeq}`;
}

/**
 * 终端管理 Store（多标签 / xterm 实例 / 激活态）。
 *
 * <p>xterm 实例与 WS {@link TerminalConnection} 挂在 {@link TerminalTab} 上，
 * 由 {@code TerminalPane} 组件负责生命周期（onMounted 建连、onBeforeUnmount 关闭）。
 */
export const useTerminalManagerStore = defineStore(
  'codify-terminal-manager',
  () => {
    /** 所有终端标签页 */
    const tabs = ref<TerminalTab[]>([]);
    /** 当前激活标签 key */
    const activeKey = ref<string>('');

    /**
     * V12：各主机终端会话记录快照（key=hostId 字符串）。
     *
     * <p>标签关闭时由 closeTab / TerminalPane 卸载钩子抓取 buffer 存入，
     * 供考试交卷时补传已关闭终端的「命令+输出」；同一主机重复开终端以最后一次为准。
     */
    const transcripts = ref<Record<string, string>>({});

    /** 保存指定主机的终端会话快照 */
    function saveTranscriptForHost(hostId: number, text: string) {
      if (!text.trim()) return;
      transcripts.value[String(hostId)] = text;
    }

    /** 从仍存活的 xterm 实例抓取快照（term 可能已被 dispose，静默跳过） */
    function captureTabTranscript(tab: TerminalTab) {
      if (tab.hostId == null || !tab.term) return;
      try {
        saveTranscriptForHost(tab.hostId, extractTerminalTranscript(tab.term));
      } catch {
        // 终端已释放 / buffer 不可读，忽略
      }
    }

    /** 新增一个基于已有主机的终端标签并激活 */
    function addHostTab(hostId: number, examSessionId?: number, examAnswerId?: number): TerminalTab {
      const key = nextKey();
      const tab: TerminalTab = {
        key,
        title: `主机 #${hostId}`,
        hostId,
        examSessionId,
        examAnswerId,
        mode: 'host',
        status: 'connecting',
      };
      tabs.value.push(tab);
      activeKey.value = key;
      return tab;
    }

    /** 新增一个手动连接的终端标签并激活 */
    function addAdhocTab(params: ConnectionRequest): TerminalTab {
      const key = nextKey();
      const tab: TerminalTab = {
        key,
        title: `${params.username}@${params.host}:${params.port}`,
        adhocParams: { ...params },
        mode: 'adhoc',
        status: 'connecting',
      };
      tabs.value.push(tab);
      activeKey.value = key;
      return tab;
    }

    /** 关闭指定标签（同时关闭连接 / 释放 xterm） */
    function closeTab(key: string) {
      const idx = tabs.value.findIndex((t) => t.key === key);
      if (idx === -1) {
        return;
      }
      const tab = tabs.value[idx];
      if (!tab) {
        return;
      }
      // V12：释放 xterm 前先抓终端会话快照（考试交卷时补传）
      captureTabTranscript(tab);
      try {
        tab.conn?.close();
      } catch {
        // 忽略关闭异常
      }
      try {
        tab.term?.dispose();
      } catch {
        // 忽略释放异常
      }
      tabs.value.splice(idx, 1);
      if (activeKey.value === key) {
        const next = tabs.value[idx] ?? tabs.value[idx - 1] ?? tabs.value[0];
        activeKey.value = next ? next.key : '';
      }
    }

    /** 切换激活标签 */
    function setActive(key: string) {
      activeKey.value = key;
    }

    /** 更新指定标签的状态 */
    function setStatus(key: string, status: TerminalState) {
      const tab = tabs.value.find((t) => t.key === key);
      if (tab) {
        tab.status = status;
      }
    }

    /** 获取当前激活标签 */
    function getActive(): TerminalTab | undefined {
      return tabs.value.find((t) => t.key === activeKey.value);
    }

    /**
     * 向当前激活且已连接的终端发送数据。
     *
     * <p>内部按行拆分，逐行补 {@code \r}（模拟回车执行）；
     * 无激活标签或未连接时静默忽略（由调用方负责 {@code msg.warning}）。
     */
    function sendToActive(data: string) {
      const active = getActive();
      if (!active || active.status !== 'connected' || !active.conn) {
        return;
      }
      const lines = (data ?? '').split('\n');
      for (const line of lines) {
        active.conn.send(`${line}\r`);
      }
    }

    return {
      tabs,
      activeKey,
      transcripts,
      saveTranscriptForHost,
      captureTabTranscript,
      addHostTab,
      addAdhocTab,
      closeTab,
      setActive,
      setStatus,
      sendToActive,
      getActive,
    };
  },
);

// 兼容未安装 ant-design-vue 静态方法的场景，提供一个兜底提示
if (!msg.warning) {
  // message 由 bootstrap.ts 的 app.use(Antd) 注入样式，此处仅为类型兜底
  // eslint-disable-next-line no-console
  console.warn('[terminal-manager] ant-design-vue message 未就绪');
}
