package io.github.kevin.codify.service;

import io.github.kevin.codify.common.PageResult;
import io.github.kevin.codify.web.dto.resp.MessageDTO;
import java.time.LocalDateTime;

public interface MessageService {

    PageResult<MessageDTO> list(boolean unreadOnly, long current, long size);

    long unreadCount();

    void markRead(Long id);

    int markAllRead();

    int deleteReadMessagesOlderThan(LocalDateTime cutoff, int batchSize);
}
