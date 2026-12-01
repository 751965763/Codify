import { requestClient } from '#/api/request';

export interface MessageDTO {
  id: number;
  type: string;
  title: string;
  content: string;
  payload: null | Record<string, unknown>;
  read: boolean;
  createdAt: string;
}

export interface MessagePage {
  records: MessageDTO[];
  total: number;
  current: number;
  size: number;
  pages: number;
}

export namespace MessageApi {
  export async function list(params: {
    current: number;
    size: number;
    unreadOnly?: boolean;
  }): Promise<MessagePage> {
    return requestClient.get<MessagePage>('/v1/messages', { params });
  }

  export async function unreadCount(): Promise<number> {
    const result = await requestClient.get<{ count: number }>(
      '/v1/messages/unread-count',
    );
    return result.count;
  }

  export async function markRead(id: number): Promise<void> {
    await requestClient.patch(`/v1/messages/${id}/read`);
  }

  export async function markAllRead(): Promise<number> {
    const result = await requestClient.post<{ updated: number }>(
      '/v1/messages/read-all',
    );
    return result.updated;
  }
}
