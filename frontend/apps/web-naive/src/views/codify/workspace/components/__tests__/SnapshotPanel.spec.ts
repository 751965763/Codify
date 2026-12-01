import { createApp, defineComponent, h, nextTick, reactive } from 'vue';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

const { snapshotApi } = vi.hoisted(() => ({
  snapshotApi: {
    giteaRepository: vi.fn(),
    page: vi.fn(),
  },
}));

vi.mock('#/api/codify/snapshot', () => ({ snapshotApi }));
vi.mock('../SnapshotDiffModal.vue', () => ({
  default: defineComponent({ render: () => h('div') }),
}));
vi.mock('naive-ui', async () => {
  const { defineComponent, h } = await import('vue');
  const stub = defineComponent({
    setup(_, { slots }) {
      return () => h('div', slots.default?.());
    },
  });
  return {
    NButton: stub,
    NDrawer: stub,
    NDrawerContent: stub,
    NEmpty: stub,
    NInput: stub,
    NModal: stub,
    NPagination: stub,
    NPopconfirm: stub,
    NSpin: stub,
    NTag: stub,
    useMessage: () => ({ error: vi.fn(), info: vi.fn(), success: vi.fn() }),
  };
});

import SnapshotPanel from '../SnapshotPanel.vue';

async function settle() {
  await nextTick();
  await Promise.resolve();
  await nextTick();
}

describe('SnapshotPanel workspace lifecycle', () => {
  let app: ReturnType<typeof createApp> | undefined;
  let host: HTMLDivElement;

  beforeEach(() => {
    vi.clearAllMocks();
    snapshotApi.page.mockResolvedValue({ records: [], total: 0 });
    snapshotApi.giteaRepository.mockResolvedValue(null);
    host = document.createElement('div');
    document.body.append(host);
  });

  afterEach(() => {
    app?.unmount();
    host.remove();
  });

  it('占位工作区与关闭面板不发起请求，ID 就绪并打开后加载', async () => {
    const props = reactive({ show: false, workspaceId: 0 });
    app = createApp({ render: () => h(SnapshotPanel, props) });
    app.mount(host);
    await settle();
    expect(snapshotApi.page).not.toHaveBeenCalled();

    props.show = true;
    await settle();
    expect(snapshotApi.page).not.toHaveBeenCalled();
    expect(snapshotApi.giteaRepository).not.toHaveBeenCalled();

    props.workspaceId = 1;
    await settle();
    expect(snapshotApi.page).toHaveBeenCalledWith(1, 1, 50);
    expect(snapshotApi.giteaRepository).toHaveBeenCalledWith(1);
  });

  it('工作区切换为占位 ID 时不再请求快照接口', async () => {
    const props = reactive({ show: true, workspaceId: 1 });
    app = createApp({ render: () => h(SnapshotPanel, props) });
    app.mount(host);
    await settle();
    vi.clearAllMocks();

    props.workspaceId = 0;
    await settle();
    expect(snapshotApi.page).not.toHaveBeenCalled();
    expect(snapshotApi.giteaRepository).not.toHaveBeenCalled();

    props.show = false;
    await settle();
    expect(snapshotApi.page).not.toHaveBeenCalled();
    expect(snapshotApi.giteaRepository).not.toHaveBeenCalled();
  });
});
