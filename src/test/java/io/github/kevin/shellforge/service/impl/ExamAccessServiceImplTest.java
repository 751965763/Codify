package io.github.kevin.shellforge.service.impl;

import io.github.kevin.shellforge.entity.ExamHost;
import io.github.kevin.shellforge.entity.ExamSession;
import io.github.kevin.shellforge.mapper.ExamHostMapper;
import io.github.kevin.shellforge.mapper.ExamSessionMapper;
import io.github.kevin.shellforge.mapper.HostMapper;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 考试主机访问控制单元测试（V11，纯 JUnit5 + Mockito，不依赖数据库）。
 *
 * <p>覆盖规则（主理人拍板口径）：
 * ①无进行中考试会话→放行；②有进行中会话且 exam_host 为空→放行（自选主机+留痕）；
 * ③有进行中会话且 hostId 在 exam_host 集合内→放行；④hostId 不在集合内→拒绝；
 * ⑤内部异常→fail-close 拒绝。
 */
@DisplayName("ExamAccessService 考试主机访问控制")
class ExamAccessServiceImplTest {

    private final ExamSessionMapper examSessionMapper = mock(ExamSessionMapper.class);
    private final ExamHostMapper examHostMapper = mock(ExamHostMapper.class);
    private final HostMapper hostMapper = mock(HostMapper.class);

    private final ExamAccessServiceImpl service =
            new ExamAccessServiceImpl(examSessionMapper, examHostMapper, hostMapper);

    private void stubActiveSession(Long examId) {
        ExamSession session = new ExamSession();
        session.setId(1L);
        session.setExamId(examId);
        session.setUserId(100L);
        session.setStatus("ENTERED");
        session.setDeadline(LocalDateTime.now().plusHours(1));
        when(examSessionMapper.selectOne(any())).thenReturn(session);
    }

    private ExamHost examHost(Long examId, Long hostId) {
        ExamHost eh = new ExamHost();
        eh.setExamId(examId);
        eh.setHostId(hostId);
        return eh;
    }

    @Test
    @DisplayName("无进行中考试会话 → 放行（练习照旧）")
    void noActiveSession_allowed() {
        when(examSessionMapper.selectOne(any())).thenReturn(null);
        assertThat(service.isHostAllowedForUser(100L, 7L)).isTrue();
    }

    @Test
    @DisplayName("有进行中会话且 exam_host 为空 → 放行（学生自选主机 + 留痕）")
    void activeSessionEmptyHosts_allowed() {
        stubActiveSession(5L);
        when(examHostMapper.selectList(any())).thenReturn(List.of());
        assertThat(service.isHostAllowedForUser(100L, 7L)).isTrue();
    }

    @Test
    @DisplayName("有进行中会话且 hostId 在 exam_host 集合内 → 放行")
    void activeSessionHostInScope_allowed() {
        stubActiveSession(5L);
        when(examHostMapper.selectList(any()))
                .thenReturn(List.of(examHost(5L, 7L), examHost(5L, 8L)));
        assertThat(service.isHostAllowedForUser(100L, 7L)).isTrue();
    }

    @Test
    @DisplayName("有进行中会话且 hostId 不在 exam_host 集合内 → 拒绝（fail-close）")
    void activeSessionHostOutOfScope_rejected() {
        stubActiveSession(5L);
        when(examHostMapper.selectList(any()))
                .thenReturn(List.of(examHost(5L, 7L), examHost(5L, 8L)));
        assertThat(service.isHostAllowedForUser(100L, 99L)).isFalse();
    }

    @Test
    @DisplayName("内部异常 → fail-close 拒绝")
    void internalError_failClosed() {
        stubActiveSession(5L);
        when(examHostMapper.selectList(any())).thenThrow(new RuntimeException("db down"));
        assertThat(service.isHostAllowedForUser(100L, 7L)).isFalse();
    }
}
