package io.github.kevin.codify.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.entity.SysMessage;
import io.github.kevin.codify.mapper.SysMessageMapper;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class MessageServiceTest {

    @Mock
    private SysMessageMapper messageMapper;
    @Spy
    private ObjectMapper objectMapper = new ObjectMapper();
    @InjectMocks
    private MessageServiceImpl service;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(
                new MapperBuilderAssistant(new MybatisConfiguration(), ""), SysMessage.class);
    }

    @Test
    void listIsLimitedToCurrentUserAndParsesMessage() {
        try (MockedStatic<StpUtil> login = login()) {
            SysMessage message = message(9L, 7L, "SUBMIT_GRADED", "{\"score\":92}");
            Page<SysMessage> page = new Page<>(2, 100, 1);
            page.setRecords(List.of(message));
            when(messageMapper.selectPage(any(), any())).thenReturn(page);

            var result = service.list(true, 2, 1000);

            assertThat(result.current()).isEqualTo(2);
            assertThat(result.size()).isEqualTo(100);
            assertThat(result.records()).singleElement().satisfies(dto -> {
                assertThat(dto.id()).isEqualTo(9L);
                assertThat(dto.title()).isEqualTo("作业已评分");
                assertThat(dto.content()).isEqualTo("92 分");
                assertThat(dto.read()).isFalse();
            });
        }
    }

    @Test
    void unreadCountUsesCurrentUser() {
        try (MockedStatic<StpUtil> login = login()) {
            when(messageMapper.selectCount(any())).thenReturn(3L);

            assertThat(service.unreadCount()).isEqualTo(3L);
            verify(messageMapper).selectCount(any());
        }
    }

    @Test
    void markReadUpdateIncludesReceiverCondition() {
        try (MockedStatic<StpUtil> login = login()) {
            when(messageMapper.update(any(), any())).thenReturn(1);

            service.markRead(9L);

            ArgumentCaptor<Wrapper<SysMessage>> captor = wrapperCaptor();
            verify(messageMapper).update(any(), captor.capture());
            String sql = captor.getValue().getSqlSegment();
            assertThat(sql).contains("user_id", "id", "read_at");
        }
    }

    @Test
    void markingAnotherUsersMessageDoesNotSucceed() {
        try (MockedStatic<StpUtil> login = login()) {
            when(messageMapper.update(any(), any())).thenReturn(0);

            assertThatThrownBy(() -> service.markRead(99L))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("不存在或已读");
        }
    }

    @Test
    void markAllReadAlsoUsesCurrentUser() {
        try (MockedStatic<StpUtil> login = login()) {
            when(messageMapper.update(any(), any())).thenReturn(2);

            assertThat(service.markAllRead()).isEqualTo(2);

            ArgumentCaptor<Wrapper<SysMessage>> captor = wrapperCaptor();
            verify(messageMapper).update(any(), captor.capture());
            assertThat(captor.getValue().getSqlSegment()).contains("user_id", "read_at");
        }
    }

    @Test
    void retentionOnlyDeletesBoundedReadMessages() {
        SysMessage message = message(9L, 7L, "SUBMIT_SUCCESS", null);
        message.setReadAt(LocalDateTime.now().minusDays(1));
        when(messageMapper.selectList(any())).thenReturn(List.of(message));
        when(messageMapper.deleteByIds(any())).thenReturn(1);
        LocalDateTime cutoff = LocalDateTime.now().minusDays(90);

        assertThat(service.deleteReadMessagesOlderThan(cutoff, 500)).isEqualTo(1);

        ArgumentCaptor<Wrapper<SysMessage>> captor = wrapperCaptor();
        verify(messageMapper).selectList(captor.capture());
        assertThat(captor.getValue().getSqlSegment())
                .contains("read_at", "created_at", "LIMIT 500");
        verify(messageMapper).deleteByIds(List.of(9L));
        assertThatThrownBy(() -> service.deleteReadMessagesOlderThan(null, 500))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static MockedStatic<StpUtil> login() {
        MockedStatic<StpUtil> login = mockStatic(StpUtil.class);
        login.when(StpUtil::getLoginIdAsLong).thenReturn(7L);
        return login;
    }

    private static SysMessage message(Long id, Long userId, String type, String json) {
        SysMessage message = new SysMessage();
        message.setId(id);
        message.setUserId(userId);
        message.setType(type);
        message.setPayloadJson(json);
        message.setCreatedAt(LocalDateTime.now());
        return message;
    }

    @SuppressWarnings("unchecked")
    private static ArgumentCaptor<Wrapper<SysMessage>> wrapperCaptor() {
        return ArgumentCaptor.forClass(Wrapper.class);
    }
}
