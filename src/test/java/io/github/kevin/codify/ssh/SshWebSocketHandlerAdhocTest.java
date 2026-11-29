package io.github.kevin.codify.ssh;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.github.kevin.codify.service.ExamAccessService;
import io.github.kevin.codify.service.PracticeService;
import io.github.kevin.codify.web.dto.req.ConnectionRequest;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

@DisplayName("ad-hoc SSH 建连前考试范围复核")
class SshWebSocketHandlerAdhocTest {

    private static final String CONNECT_MESSAGE = """
            {"type":"connect","host":"10.0.0.8","port":22,"username":"student",
             "authType":"PASSWORD","password":"secret"}
            """;

    private final SshSessionManager sessionManager = mock(SshSessionManager.class);
    private final PracticeService practiceService = mock(PracticeService.class);
    private final ExamAccessService examAccessService = mock(ExamAccessService.class);
    private final SshWebSocketHandler handler =
            new SshWebSocketHandler(sessionManager, practiceService, examAccessService);
    private final WebSocketSession session = mock(WebSocketSession.class);
    private final Map<String, Object> attributes = new HashMap<>();

    @BeforeEach
    void setUp() throws Exception {
        attributes.put("mode", "adhoc");
        attributes.put("wsSessionId", "ws-1");
        attributes.put("userId", 7L);
        when(session.getAttributes()).thenReturn(attributes);
        when(session.getId()).thenReturn("ws-1");
        when(session.isOpen()).thenReturn(true);
        when(sessionManager.buildAdhocKey("ws-1")).thenReturn("adhoc:ws-1");
    }

    @Test
    @DisplayName("存在进行中考试时拒绝 ad-hoc 建连并关闭会话")
    void activeExamRejectsInlineConnection() throws IOException {
        when(examAccessService.hasActiveExam(7L)).thenReturn(true);

        handler.handleTextMessage(session, new TextMessage(CONNECT_MESSAGE));

        verify(sessionManager, never()).connectInline(any(), any(), any());
        verify(session).close();
        assertThat(sentMessages()).anySatisfy(payload -> assertThat(payload)
                .contains("考试期间禁止 ad-hoc SSH 连接"));
    }

    @Test
    @DisplayName("缺失用户身份时拒绝 ad-hoc 建连")
    void missingUserRejectsInlineConnection() throws IOException {
        attributes.remove("userId");

        handler.handleTextMessage(session, new TextMessage(CONNECT_MESSAGE));

        verify(examAccessService, never()).hasActiveExam(anyLong());
        verify(sessionManager, never()).connectInline(any(), any(), any());
        verify(session).close();
    }

    @Test
    @DisplayName("考试状态校验异常时拒绝 ad-hoc 建连")
    void examCheckFailureRejectsInlineConnection() throws IOException {
        when(examAccessService.hasActiveExam(7L)).thenThrow(new IllegalStateException("db down"));

        handler.handleTextMessage(session, new TextMessage(CONNECT_MESSAGE));

        verify(sessionManager, never()).connectInline(any(), any(), any());
        verify(session).close();
        assertThat(sentMessages()).anySatisfy(payload -> assertThat(payload).contains("db down"));
    }

    @Test
    @DisplayName("无进行中考试时允许 ad-hoc 建连")
    void noActiveExamAllowsInlineConnection() throws Exception {
        when(examAccessService.hasActiveExam(7L)).thenReturn(false);

        handler.handleTextMessage(session, new TextMessage(CONNECT_MESSAGE));

        ArgumentCaptor<ConnectionRequest> requestCaptor = ArgumentCaptor.forClass(ConnectionRequest.class);
        verify(sessionManager).connectInline(requestCaptor.capture(), eq("ws-1"), eq(session));
        assertThat(requestCaptor.getValue().getHost()).isEqualTo("10.0.0.8");
        assertThat(requestCaptor.getValue().getUsername()).isEqualTo("student");
        assertThat(sentMessages()).anySatisfy(payload -> assertThat(payload).contains("已连接"));
        verify(session, never()).close();
    }

    private java.util.List<String> sentMessages() throws IOException {
        ArgumentCaptor<TextMessage> messageCaptor = ArgumentCaptor.forClass(TextMessage.class);
        verify(session, org.mockito.Mockito.atLeastOnce()).sendMessage(messageCaptor.capture());
        return messageCaptor.getAllValues().stream().map(TextMessage::getPayload).toList();
    }
}
