package io.github.kevin.codify.service.impl;

import io.github.kevin.codify.entity.BrowserError;
import io.github.kevin.codify.mapper.BrowserErrorMapper;
import io.github.kevin.codify.service.BrowserErrorService;
import io.github.kevin.codify.web.dto.req.BrowserErrorItem;
import io.github.kevin.codify.web.dto.req.BrowserErrorReportRequest;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class BrowserErrorServiceImpl implements BrowserErrorService {

    private static final int MAX_BATCH = 200;
    private static final int MAX_MESSAGE_LEN = 2048;
    private final BrowserErrorMapper browserErrorMapper;

    @Override
    @Transactional
    public int report(BrowserErrorReportRequest request) {
        List<BrowserErrorItem> items = request.getItems();
        int saved = 0;
        for (BrowserErrorItem item : items) {
            if (saved >= MAX_BATCH) {
                break;
            }
            BrowserError error = new BrowserError();
            error.setWorkspaceId(request.getWorkspaceId());
            error.setType(item.getType() == null ? "error" : item.getType());
            error.setMessage(truncate(item.getMessage(), MAX_MESSAGE_LEN));
            error.setFilePath(item.getFilePath());
            error.setLineNo(item.getLineNumber());
            error.setLevel(item.getLevel() == null ? "error" : item.getLevel());
            error.setCapturedAt(item.getCapturedAt() == null
                    ? LocalDateTime.now() : item.getCapturedAt());
            browserErrorMapper.insert(error);
            saved++;
        }
        log.debug("browser-errors 上报 workspace={} saved={}/{}", request.getWorkspaceId(),
                saved, items.size());
        return saved;
    }

    private String truncate(String message, int max) {
        if (message == null) {
            return "";
        }
        return message.length() <= max ? message : message.substring(0, max);
    }
}
