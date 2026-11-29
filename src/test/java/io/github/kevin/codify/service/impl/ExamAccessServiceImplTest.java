package io.github.kevin.codify.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import cn.dev33.satoken.stp.StpUtil;
import io.github.kevin.codify.converter.HostConvertMapper;
import io.github.kevin.codify.entity.ExamHost;
import io.github.kevin.codify.entity.ExamSession;
import io.github.kevin.codify.entity.Host;
import io.github.kevin.codify.mapper.ExamHostMapper;
import io.github.kevin.codify.mapper.ExamSessionMapper;
import io.github.kevin.codify.mapper.HostMapper;
import io.github.kevin.codify.web.dto.resp.HostDTO;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("ExamAccessService 考试主机访问控制")
class ExamAccessServiceImplTest {

    private final ExamSessionMapper examSessionMapper = mock(ExamSessionMapper.class);
    private final ExamHostMapper examHostMapper = mock(ExamHostMapper.class);
    private final HostMapper hostMapper = mock(HostMapper.class);
    private final HostConvertMapper hostConvertMapper = mock(HostConvertMapper.class);
    private final ExamAccessServiceImpl service =
            new ExamAccessServiceImpl(examSessionMapper, examHostMapper, hostMapper, hostConvertMapper);

    private void stubActiveSessions(ExamSession... sessions) {
        when(examSessionMapper.selectActiveListByUser(
                anyLong(), anyString(), any(LocalDateTime.class))).thenReturn(List.of(sessions));
    }

    private static ExamSession activeSession(Long examId) {
        ExamSession session = new ExamSession();
        session.setExamId(examId);
        session.setUserId(100L);
        session.setStatus("ENTERED");
        session.setDeadline(LocalDateTime.now().plusHours(1));
        return session;
    }

    private static ExamHost examHost(Long examId, Long hostId) {
        ExamHost host = new ExamHost();
        host.setExamId(examId);
        host.setHostId(hostId);
        return host;
    }

    @Test
    @DisplayName("无进行中考试会话时放行练习主机")
    void noActiveSession_allowed() {
        assertThat(service.isHostAllowedForUser(100L, 7L)).isTrue();
    }

    @Test
    @DisplayName("考试主机集合为空时允许自选主机")
    void activeSessionEmptyHosts_allowed() {
        stubActiveSessions(activeSession(5L));
        when(examHostMapper.selectList(any())).thenReturn(List.of());
        assertThat(service.isHostAllowedForUser(100L, 7L)).isTrue();
    }

    @Test
    @DisplayName("主机在考试集合内时放行")
    void activeSessionHostInScope_allowed() {
        stubActiveSessions(activeSession(5L));
        when(examHostMapper.selectList(any())).thenReturn(List.of(examHost(5L, 7L)));
        assertThat(service.isHostAllowedForUser(100L, 7L)).isTrue();
    }

    @Test
    @DisplayName("主机不在考试集合内时拒绝")
    void activeSessionHostOutOfScope_rejected() {
        stubActiveSessions(activeSession(5L));
        when(examHostMapper.selectList(any())).thenReturn(List.of(examHost(5L, 8L)));
        assertThat(service.isHostAllowedForUser(100L, 7L)).isFalse();
    }

    @Test
    @DisplayName("同时存在受限考试和宽松考试时仍执行受限考试范围")
    void multipleActiveSessions_cannotBypassRestrictedExam() {
        stubActiveSessions(activeSession(5L), activeSession(6L));
        when(examHostMapper.selectList(any())).thenReturn(List.of(examHost(5L, 8L)));
        assertThat(service.isHostAllowedForUser(100L, 7L)).isFalse();
    }

    @Test
    @DisplayName("多个考试都允许目标主机时放行")
    void multipleActiveSessions_allAllowHost() {
        stubActiveSessions(activeSession(5L), activeSession(6L));
        when(examHostMapper.selectList(any()))
                .thenReturn(List.of(examHost(5L, 7L), examHost(6L, 7L)));
        assertThat(service.isHostAllowedForUser(100L, 7L)).isTrue();
    }

    @Test
    @DisplayName("考试管控查询异常时拒绝")
    void internalError_failClosed() {
        stubActiveSessions(activeSession(5L));
        when(examHostMapper.selectList(any())).thenThrow(new RuntimeException("db down"));
        assertThat(service.isHostAllowedForUser(100L, 7L)).isFalse();
    }

    @Test
    @DisplayName("无进行中考试时不构成显式共享")
    void sharedHost_noActiveSession_rejected() {
        assertThat(service.isHostSharedForUser(100L, 7L)).isFalse();
    }

    @Test
    @DisplayName("考试主机集合为空时不构成显式共享")
    void sharedHost_emptyScope_rejected() {
        stubActiveSessions(activeSession(5L));
        when(examHostMapper.selectList(any())).thenReturn(List.of());
        assertThat(service.isHostSharedForUser(100L, 7L)).isFalse();
    }

    @Test
    @DisplayName("任一进行中考试显式共享主机时允许")
    void sharedHost_inScope_allowed() {
        stubActiveSessions(activeSession(5L), activeSession(6L));
        when(examHostMapper.selectList(any()))
                .thenReturn(List.of(examHost(5L, 8L), examHost(6L, 7L)));
        assertThat(service.isHostSharedForUser(100L, 7L)).isTrue();
    }

    @Test
    @DisplayName("共享校验异常时拒绝")
    void sharedHost_error_rejected() {
        stubActiveSessions(activeSession(5L));
        when(examHostMapper.selectList(any())).thenThrow(new RuntimeException("db down"));
        assertThat(service.isHostSharedForUser(100L, 7L)).isFalse();
    }

    @Test
    @DisplayName("ad-hoc 考试状态查询覆盖无考试、有考试和异常")
    void activeExamStatus_failClosedForAdHoc() {
        assertThat(service.hasActiveExam(100L)).isFalse();
        stubActiveSessions(activeSession(5L));
        assertThat(service.hasActiveExam(100L)).isTrue();
        when(examSessionMapper.selectActiveListByUser(
                anyLong(), anyString(), any(LocalDateTime.class))).thenThrow(new RuntimeException("db down"));
        assertThat(service.hasActiveExam(100L)).isTrue();
        assertThat(service.hasActiveExam(null)).isTrue();
    }

    @Test
    @DisplayName("学生仅能读取本人已进入考试的可用主机")
    void studentHostList_requiresMatchingActiveSession() {
        stubActiveSessions(activeSession(5L));
        Host host = new Host();
        host.setId(7L);
        HostDTO dto = new HostDTO();
        when(examHostMapper.selectList(any())).thenReturn(List.of(examHost(5L, 7L)));
        when(hostMapper.selectBatchIds(List.of(7L))).thenReturn(List.of(host));
        when(hostConvertMapper.toDTO(host)).thenReturn(dto);
        try (var stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::isLogin).thenReturn(true);
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(100L);
            stp.when(() -> StpUtil.hasPermission("exam:paper:manage")).thenReturn(false);

            assertThat(service.listExamHostDTOs(5L)).containsExactly(dto);
            assertThat(service.listExamHostDTOs(6L)).isEmpty();
            verify(hostMapper).selectBatchIds(List.of(7L));
        }
    }

    @Test
    @DisplayName("考试管理者可读取考试主机，未登录用户得到空列表")
    void managerHostList_allowedAndAnonymousDenied() {
        Host host = new Host();
        host.setId(7L);
        HostDTO dto = new HostDTO();
        when(examHostMapper.selectList(any())).thenReturn(List.of(examHost(5L, 7L)));
        when(hostMapper.selectBatchIds(List.of(7L))).thenReturn(List.of(host));
        when(hostConvertMapper.toDTO(host)).thenReturn(dto);
        try (var stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::isLogin).thenReturn(true);
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(100L);
            stp.when(() -> StpUtil.hasPermission("exam:paper:manage")).thenReturn(true);
            assertThat(service.listExamHostDTOs(5L)).containsExactly(dto);

            stp.when(StpUtil::isLogin).thenReturn(false);
            assertThat(service.listExamHostDTOs(5L)).isEmpty();
        }
    }

    @Test
    @DisplayName("考试主机列表查询异常时返回空列表")
    void hostList_errorReturnsEmpty() {
        stubActiveSessions(activeSession(5L));
        when(examHostMapper.selectList(any())).thenThrow(new RuntimeException("db down"));
        try (var stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::isLogin).thenReturn(true);
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(100L);
            stp.when(() -> StpUtil.hasPermission("exam:paper:manage")).thenReturn(false);
            assertThat(service.listExamHostDTOs(5L)).isEmpty();
        }
    }
}
