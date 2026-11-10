import { defineStore } from 'pinia';
import { ref } from 'vue';
import type { TerminalState } from '#/api/shellforge/ws';

/**
 * ShellForge 轻量状态：按主机记录终端连接状态（setup store 风格）。
 */
export const useTerminalStore = defineStore('shellforge-terminal', () => {
  const statuses = ref<Record<string, TerminalState>>({});

  function setStatus(hostId: string | number, state: TerminalState) {
    statuses.value[`${hostId}`] = state;
  }

  function getStatus(hostId: string | number): TerminalState {
    return statuses.value[`${hostId}`] ?? 'disconnected';
  }

  return { statuses, setStatus, getStatus };
});
