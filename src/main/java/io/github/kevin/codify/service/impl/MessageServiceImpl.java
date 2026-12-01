package io.github.kevin.codify.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.common.PageResult;
import io.github.kevin.codify.entity.SysMessage;
import io.github.kevin.codify.mapper.SysMessageMapper;
import io.github.kevin.codify.service.MessageService;
import io.github.kevin.codify.web.dto.resp.MessageDTO;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MessageServiceImpl implements MessageService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final Map<String, String> TYPE_TITLES = Map.of(
            "SUBMIT_SUCCESS", "作业提交成功",
            "SUBMIT_FAIL", "作业提交失败",
            "SUBMIT_GRADED", "作业已评分",
            "HELP_CREATED", "求助分享已创建",
            "HELP_COMMENT", "求助有新批注",
            "HELP_STATUS", "求助状态已更新");

    private final SysMessageMapper messageMapper;
    private final ObjectMapper objectMapper;

    @Override
    @Transactional(readOnly = true)
    public PageResult<MessageDTO> list(boolean unreadOnly, long current, long size) {
        long safeSize = Math.max(1, Math.min(size, MAX_PAGE_SIZE));
        long safeCurrent = Math.max(1, current);
        LambdaQueryWrapper<SysMessage> query = new LambdaQueryWrapper<SysMessage>()
                .eq(SysMessage::getUserId, currentUserId())
                .eq(unreadOnly, SysMessage::getReadAt, null)
                .orderByDesc(SysMessage::getCreatedAt)
                .orderByDesc(SysMessage::getId);
        PageResult<SysMessage> page = PageResult.of(messageMapper.selectPage(
                new Page<>(safeCurrent, safeSize), query));
        return new PageResult<>(page.records().stream().map(this::toDTO).toList(),
                page.total(), page.current(), page.size(), page.pages());
    }

    @Override
    @Transactional(readOnly = true)
    public long unreadCount() {
        return messageMapper.selectCount(new LambdaQueryWrapper<SysMessage>()
                .eq(SysMessage::getUserId, currentUserId()).isNull(SysMessage::getReadAt));
    }

    @Override
    @Transactional
    public void markRead(Long id) {
        if (id == null) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "消息 ID 不能为空");
        }
        int updated = messageMapper.update(null, new LambdaUpdateWrapper<SysMessage>()
                .eq(SysMessage::getId, id).eq(SysMessage::getUserId, currentUserId())
                .isNull(SysMessage::getReadAt).set(SysMessage::getReadAt, LocalDateTime.now()));
        if (updated == 0) {
            throw new BusinessException(ApiCode.NOT_FOUND, "消息不存在或已读");
        }
    }

    @Override
    @Transactional
    public int markAllRead() {
        return messageMapper.update(null, new LambdaUpdateWrapper<SysMessage>()
                .eq(SysMessage::getUserId, currentUserId()).isNull(SysMessage::getReadAt)
                .set(SysMessage::getReadAt, LocalDateTime.now()));
    }

    @Override
    @Transactional
    public int deleteReadMessagesOlderThan(LocalDateTime cutoff, int batchSize) {
        if (cutoff == null || batchSize < 1 || batchSize > 1000) {
            throw new IllegalArgumentException("消息清理参数无效");
        }
        List<SysMessage> expired = messageMapper.selectList(new LambdaQueryWrapper<SysMessage>()
                .isNotNull(SysMessage::getReadAt).lt(SysMessage::getCreatedAt, cutoff)
                .orderByAsc(SysMessage::getId).last("LIMIT " + batchSize));
        if (expired.isEmpty()) {
            return 0;
        }
        return messageMapper.deleteByIds(expired.stream().map(SysMessage::getId).toList());
    }

    private static Long currentUserId() {
        return StpUtil.getLoginIdAsLong();
    }

    private MessageDTO toDTO(SysMessage message) {
        JsonNode payload = null;
        String title = TYPE_TITLES.getOrDefault(message.getType(), "站内消息");
        StringBuilder content = new StringBuilder();
        if (message.getPayloadJson() != null && !message.getPayloadJson().isBlank()) {
            try {
                payload = objectMapper.readTree(message.getPayloadJson());
                if (payload.isObject()) {
                    JsonNode payloadTitle = payload.get("title");
                    if (payloadTitle != null && payloadTitle.isTextual()) {
                        title = payloadTitle.asText();
                    }
                    content.append(text(payload.get("file")));
                    content.append(text(payload.get("status")));
                    appendScore(content, payload.get("score"));
                }
            } catch (Exception ignored) {
                content.append("消息详情无法解析");
            }
        }
        if (content.isEmpty()) {
            content.append("点击查看消息详情");
        }
        return new MessageDTO(message.getId(), message.getType(), title, content.toString(),
                payload, message.getReadAt() != null, message.getCreatedAt());
    }

    private static String text(JsonNode node) {
        return node != null && node.isTextual() ? node.asText() : "";
    }

    private static void appendScore(StringBuilder content, JsonNode score) {
        if (score != null && score.isNumber()) {
            content.append(score.asText()).append(" 分");
        }
    }
}
