import { defineStore } from 'pinia';

import { MessageApi, type MessageDTO } from '#/api/codify/message';

export const useMessageStore = defineStore('codify-message', {
  state: () => ({
    unreadCount: 0,
    latest: [] as MessageDTO[],
  }),
  actions: {
    async refreshUnread() {
      this.unreadCount = await MessageApi.unreadCount();
    },
    async refreshLatest() {
      const page = await MessageApi.list({ current: 1, size: 6 });
      this.latest = page.records;
      await this.refreshUnread();
    },
    async markRead(id: number) {
      await MessageApi.markRead(id);
      this.unreadCount = Math.max(0, this.unreadCount - 1);
      const item = this.latest.find((message) => message.id === id);
      if (item) item.read = true;
    },
    async markAllRead() {
      await MessageApi.markAllRead();
      this.unreadCount = 0;
      this.latest.forEach((item) => {
        item.read = true;
      });
    },
  },
});
