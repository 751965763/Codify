<script setup lang="ts">
defineOptions({ name: 'TerminalManage' });
import { computed, onMounted, reactive, ref, resolveDirective } from 'vue';
import { useRoute } from 'vue-router';
import { darkTheme, NConfigProvider, useMessage } from 'naive-ui';
import {
  AddIcon,
  ChevronDownIcon,
  ChevronUpIcon,
  DesktopIcon,
  DisconnectIcon,
  SettingIcon,
  ZapIcon,
} from '../icons';
import { useTerminalManagerStore } from '#/store/terminal-manager';
import TerminalPane from '#/views/shellforge/components/TerminalPane.vue';
import TerminalSettings from '#/views/shellforge/components/TerminalSettings.vue';
import { hostApi, type HostDTO } from '#/api/shellforge/host';
import {
  listQuickCommandGroups,
  pageQuickCommands,
  type QuickCommandDTO,
  type QuickCommandGroupDTO,
} from '#/api/shellforge/quick-command';

const route = useRoute();
const message = useMessage();
const terminalManager = useTerminalManagerStore();

// v-access 指令解析（必须在 setup 顶层调用）
resolveDirective('access');

// ===================== 连接栏折叠状态 =====================
const expanded = ref(true);
function toggleExpanded() {
  expanded.value = !expanded.value;
}

// ===================== 抽屉状态 =====================
const showSettingsDrawer = ref(false);
const showQuickCmdDrawer = ref(false);

// ===================== 主机列表（供选择器） =====================
const hosts = ref<HostDTO[]>([]);
const hostOptions = computed(() =>
  hosts.value.map((h) => ({
    label: `${h.name || h.ip} (${h.ip})`,
    value: h.id,
  })),
);

async function loadHosts() {
  try {
    hosts.value = (await hostApi.listHosts()) ?? [];
  } catch {
    // 拦截器统一处理
  }
}

// ===================== 新建连接（ad-hoc） =====================
const adhocForm = reactive({
  host: '',
  port: 22 as number,
  username: '',
  authType: 'PASSWORD' as 'PASSWORD' | 'KEY',
  password: '',
  privateKey: '',
  passphrase: '',
});

const authTypeOptions = [
  { label: '密码', value: 'PASSWORD' },
  { label: '私钥', value: 'KEY' },
];

function handleAdhocConnect() {
  if (!adhocForm.host || !adhocForm.username) {
    message.warning('请填写主机地址与用户名');
    return;
  }
  terminalManager.addAdhocTab({
    host: adhocForm.host,
    port: adhocForm.port || 22,
    username: adhocForm.username,
    authType: adhocForm.authType,
    password:
      adhocForm.authType === 'PASSWORD' ? adhocForm.password : undefined,
    privateKey: adhocForm.authType === 'KEY' ? adhocForm.privateKey : undefined,
    passphrase: adhocForm.passphrase || undefined,
  });
}

function applyHostTitle(id: number) {
  const tab = terminalManager.tabs.find((t) => t.hostId === id);
  const host = hosts.value.find((h) => h.id === id);
  if (tab && host) {
    tab.title = host.name || host.ip || `主机 #${id}`;
  }
}

function handleSelectHost(id: number) {
  if (id == null) return;
  terminalManager.addHostTab(id);
  applyHostTitle(id);
}

function handleDisconnectAll() {
  const keys = terminalManager.tabs.map((t) => t.key);
  keys.forEach((k) => terminalManager.closeTab(k));
}

// 内层多连接 tabs：点击切换标签确实更新 store.activeKey 并高亮对应 pane
function handleTabChange(key: string) {
  terminalManager.setActive(key);
}

// ===================== 快速命令面板 =====================
const groups = ref<QuickCommandGroupDTO[]>([]);
const commandsByGroup = ref<Record<number, QuickCommandDTO[]>>({});
const activeCommandGroup = ref<number | null>(null);

async function loadQuickCommands() {
  try {
    const g = await listQuickCommandGroups();
    groups.value = g ?? [];
    if (groups.value.length && activeCommandGroup.value == null) {
      activeCommandGroup.value = groups.value[0]?.id ?? null;
    }
    const map: Record<number, QuickCommandDTO[]> = {};
    for (const grp of groups.value) {
      const res = await pageQuickCommands({
        groupId: grp.id,
        current: 1,
        size: 10000,
      });
      map[grp.id] = res?.records ?? [];
    }
    commandsByGroup.value = map;
  } catch {
    // 拦截器统一处理
  }
}

function runCommand(cmd: QuickCommandDTO) {
  const active = terminalManager.getActive();
  if (!active || active.status !== 'connected') {
    message.warning('请先连接终端');
    return;
  }
  terminalManager.sendToActive(cmd.content);
  showQuickCmdDrawer.value = false;
}

onMounted(async () => {
  await loadHosts();
  await loadQuickCommands();
  // 兼容旧路由 /terminal/:hostId 跳转带入的 hostId
  const hostId = route.query.hostId;
  if (hostId != null && hostId !== '') {
    const id = Number(hostId);
    terminalManager.addHostTab(id);
    applyHostTitle(id);
  }
});
</script>

<template>
  <div class="terminal-manage-container h-screen w-screen flex flex-col bg-[#1e1e1e] text-gray-200">
    <!-- 顶部工具栏 -->
    <div class="flex items-center justify-between px-3 py-1.5 border-b border-gray-700/50 bg-[#252526] flex-shrink-0">
      <!-- 左侧：标题 + 连接管理 -->
      <div class="flex items-center gap-3">
        <div class="flex items-center gap-2">
          <n-icon size="18" class="text-green-400"><DesktopIcon /></n-icon>
          <span class="text-sm font-medium">终端管理</span>
          <span class="text-xs text-gray-500">({{ terminalManager.tabs.length }} 个终端)</span>
        </div>
        <n-divider vertical class="!h-4 !mx-1" />
        <n-tooltip>
          <template #trigger>
            <n-button text size="small" class="!text-gray-400 hover:!text-white" @click="toggleExpanded">
              <template #icon>
                <n-icon size="14">
                  <component :is="expanded ? ChevronUpIcon : ChevronDownIcon" />
                </n-icon>
              </template>
              {{ expanded ? '收起连接栏' : '展开连接栏' }}
            </n-button>
          </template>
          {{ expanded ? '收起连接栏' : '展开连接栏' }}
        </n-tooltip>
      </div>

      <!-- 右侧：操作按钮 -->
      <div class="flex items-center gap-1">
        <n-tooltip>
          <template #trigger>
            <n-button text size="small" class="!text-gray-400 hover:!text-green-400" @click="expanded = true">
              <template #icon><n-icon size="16"><AddIcon /></n-icon></template>
            </n-button>
          </template>
          新建连接（展开连接栏）
        </n-tooltip>
        <n-tooltip>
          <template #trigger>
            <n-button text size="small" class="!text-gray-400 hover:!text-yellow-400" @click="showQuickCmdDrawer = true">
              <template #icon><n-icon size="16"><ZapIcon /></n-icon></template>
            </n-button>
          </template>
          快速命令
        </n-tooltip>
        <n-tooltip>
          <template #trigger>
            <n-button text size="small" class="!text-gray-400 hover:!text-blue-400" @click="showSettingsDrawer = true">
              <template #icon><n-icon size="16"><SettingIcon /></n-icon></template>
            </n-button>
          </template>
          终端设置
        </n-tooltip>
        <n-divider vertical class="!h-4 !mx-1" />
        <n-tooltip>
          <template #trigger>
            <n-button text size="small" class="!text-gray-400 hover:!text-red-400" @click="handleDisconnectAll">
              <template #icon><n-icon size="16"><DisconnectIcon /></n-icon></template>
            </n-button>
          </template>
          断开全部连接
        </n-tooltip>
      </div>
    </div>

    <!-- 连接栏（可折叠） -->
    <div
      v-show="expanded"
      class="flex flex-wrap items-center gap-2 px-3 py-2 border-b border-gray-700/50 bg-[#2d2d2d] flex-shrink-0"
    >
      <n-input
        v-model:value="adhocForm.host"
        placeholder="主机地址"
        size="small"
        style="width: 140px"
      />
      <n-input-number
        v-model:value="adhocForm.port"
        :min="1"
        :max="65535"
        size="small"
        style="width: 80px"
      />
      <n-input
        v-model:value="adhocForm.username"
        placeholder="用户名"
        size="small"
        style="width: 110px"
      />
      <n-select
        v-model:value="adhocForm.authType"
        :options="authTypeOptions"
        size="small"
        style="width: 80px"
      />
      <n-input
        v-if="adhocForm.authType === 'PASSWORD'"
        v-model:value="adhocForm.password"
        type="password"
        placeholder="密码"
        show-password-on="click"
        size="small"
        style="width: 120px"
      />
      <n-input
        v-else
        v-model:value="adhocForm.passphrase"
        type="password"
        placeholder="私钥口令"
        show-password-on="click"
        size="small"
        style="width: 120px"
      />
      <n-button
        v-access="'terminal:create'"
        type="primary"
        size="small"
        @click="handleAdhocConnect"
      >
        <template #icon><n-icon><AddIcon /></n-icon></template>
        连接
      </n-button>

      <n-divider vertical class="!h-5" />

      <n-select
        v-access="'host:list'"
        :options="hostOptions"
        placeholder="选择已有主机"
        size="small"
        style="width: 200px"
        @update:value="handleSelectHost"
      />
    </div>

    <!-- 终端区域（占满剩余高度） -->
    <div class="terminal-pane-wrapper flex-1 min-h-0 overflow-hidden">
      <n-tabs
        v-if="terminalManager.tabs.length"
        :value="terminalManager.activeKey"
        type="card"
        :closable="true"
        :addable="false"
        display-directives="show"
        class="h-full terminal-inner-tabs"
        @update:value="handleTabChange"
        @close="(key: string) => terminalManager.closeTab(key)"
      >
        <n-tab-pane
          v-for="tab in terminalManager.tabs"
          :key="tab.key"
          :name="tab.key"
          :tab="tab.title"
        >
          <TerminalPane :tab="tab" />
        </n-tab-pane>
      </n-tabs>
      <div
        v-else
        class="flex h-full flex-col items-center justify-center text-gray-500"
      >
        <n-icon size="56" class="text-gray-600"><DesktopIcon /></n-icon>
        <p class="mt-4 text-sm">展开连接栏，输入主机信息或选择已有主机建立连接</p>
        <p class="mt-1 text-xs text-gray-600">点击右上角「新建连接」后填写连接信息并连接</p>
      </div>
    </div>

    <!-- 设置抽屉 -->
    <n-drawer
      v-model:show="showSettingsDrawer"
      placement="right"
      :width="420"
      :mask-closable="true"
    >
      <n-drawer-content
        title="终端设置"
        closable
        :content-style="{ background: '#252526', color: '#e0e0e0' }"
        :header-style="{ background: '#252526', color: '#e0e0e0', borderBottom: '1px solid rgba(128,128,128,0.2)' }"
        :body-style="{ background: '#1e1e1e', padding: '0' }"
        :native-scrollbar="false"
      >
        <NConfigProvider :theme="darkTheme">
          <TerminalSettings />
        </NConfigProvider>
      </n-drawer-content>
    </n-drawer>

    <!-- 快速命令抽屉 -->
    <n-drawer
      v-model:show="showQuickCmdDrawer"
      placement="right"
      :width="380"
      :mask-closable="true"
    >
      <n-drawer-content
        title="快速命令"
        closable
        :content-style="{ background: '#252526', color: '#e0e0e0' }"
        :header-style="{ background: '#252526', color: '#e0e0e0', borderBottom: '1px solid rgba(128,128,128,0.2)' }"
        :body-style="{ background: '#1e1e1e', padding: '0' }"
        :native-scrollbar="false"
      >
        <NConfigProvider :theme="darkTheme">
          <div class="h-full overflow-auto p-2">
            <n-tabs
              v-if="groups.length"
              v-model:value="activeCommandGroup"
              size="small"
              type="line"
            >
              <n-tab-pane
                v-for="g in groups"
                :key="g.id"
                :name="g.id"
                :tab="g.name"
              >
                <div class="flex flex-wrap gap-2 p-2">
                  <n-tooltip
                    v-for="cmd in commandsByGroup[g.id] || []"
                    :key="cmd.id"
                  >
                    <template #trigger>
                      <n-button
                        size="small"
                        type="default"
                        class="!mb-0"
                        @click="runCommand(cmd)"
                      >
                        {{ cmd.name }}
                      </n-button>
                    </template>
                    {{ cmd.content }}
                  </n-tooltip>
                  <span
                    v-if="!(commandsByGroup[g.id] || []).length"
                    class="text-sm text-gray-400 p-2"
                  >
                    该分组暂无命令
                  </span>
                </div>
              </n-tab-pane>
            </n-tabs>
            <n-empty v-else description="暂无快速命令分组" class="py-8" />
          </div>
        </NConfigProvider>
      </n-drawer-content>
    </n-drawer>
  </div>
</template>

<style scoped>
.terminal-manage-container {
  font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, 'Helvetica Neue', Arial, sans-serif;
}

.terminal-pane-wrapper {
  background: #1e1e1e;
}

.terminal-inner-tabs {
  display: flex;
  flex-direction: column;
  height: 100%;
}
.terminal-inner-tabs :deep(.n-tabs-nav) {
  flex-shrink: 0;
  background: #252526;
  border-bottom: 1px solid rgba(128, 128, 128, 0.2);
}
.terminal-inner-tabs :deep(.n-tabs-nav .n-tab) {
  color: #969696;
  border: none !important;
  background: transparent !important;
}
.terminal-inner-tabs :deep(.n-tabs-nav .n-tab.n-tab--active) {
  color: #e0e0e0;
}
.terminal-inner-tabs :deep(.n-tabs-nav .n-tab-pane) {
  background: #1e1e1e;
}
.terminal-inner-tabs :deep(.n-tabs-content) {
  flex: 1 1 auto;
  min-height: 0;
  background: #1e1e1e;
}
.terminal-inner-tabs :deep(.n-tab-pane) {
  height: 100%;
  padding: 0 !important;
}
</style>
