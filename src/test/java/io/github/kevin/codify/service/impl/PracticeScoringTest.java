package io.github.kevin.codify.service.impl;

import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.entity.PracticeCommand;
import io.github.kevin.codify.entity.PracticeSession;
import io.github.kevin.codify.mapper.ExamRecordMapper;
import io.github.kevin.codify.mapper.PracticeCommandMapper;
import io.github.kevin.codify.mapper.PracticeSessionMapper;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Map;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

/**
 * 练习评分单元测试（领域 5：排名聚合 — 评分公式与幂等）。
 *
 * <p>以 Mockito 桩接 {@link PracticeSessionMapper}/{@link PracticeCommandMapper}，
 * 不触达数据库。评分公式内联于 {@code finishSession}：
 * {@code score = min(100, 60 + commandCount*2 + min(20, durationSec/30))}，ruleVersion=v1。
 *
 * <p>时长由 {@code Duration.between(startTime, now)} 计算，故测试通过控制 {@code startTime}
 * 与命令计数间接控制分数；并以“捕获 updateById 入参的 session”来精确断言 score/status/ruleVersion。
 * 覆盖：cmd=0,dur=0→60；大值封顶 100；公式一致性；SCORED 状态幂等（重复 finish 不重复写库）。
 */
@DisplayName("PracticeServiceImpl 评分公式与幂等")
class PracticeScoringTest {

    private final PracticeSessionMapper sessionMapper = mock(PracticeSessionMapper.class);
    private final PracticeCommandMapper commandMapper = mock(PracticeCommandMapper.class);
    private final ExamRecordMapper examRecordMapper = mock(ExamRecordMapper.class);
    private final PracticeServiceImpl service =
            new PracticeServiceImpl(sessionMapper, commandMapper, examRecordMapper);

    private PracticeSession onGoing(Long id, LocalDateTime start) {
        PracticeSession s = new PracticeSession();
        s.setId(id);
        s.setStatus("ONGOING");
        s.setStartTime(start);
        return s;
    }

    @Test
    @DisplayName("记录命令按 会话行锁 → MAX(seq)+1 → 插入 执行，不再使用 COUNT")
    void recordCommand_locksSessionThenAllocatesMaxSequence() {
        when(commandMapper.lockById(7L)).thenReturn(1);
        // 模拟已有 seq=1、3、5（中间删除过）：下一号必须为 6，COUNT+1 会得到 4。
        when(commandMapper.nextSequence(7L)).thenReturn(6);

        service.recordCommand(7L, "  ls -la\r\n");

        ArgumentCaptor<PracticeCommand> cap = ArgumentCaptor.forClass(PracticeCommand.class);
        InOrder order = inOrder(commandMapper);
        order.verify(commandMapper).lockById(7L);
        order.verify(commandMapper).nextSequence(7L);
        order.verify(commandMapper).insert(cap.capture());
        verifyNoMoreInteractions(commandMapper);
        verify(commandMapper, never()).selectCount(any());

        PracticeCommand saved = cap.getValue();
        assertThat(saved.getSessionId()).isEqualTo(7L);
        assertThat(saved.getSeq()).isEqualTo(6);
        assertThat(saved.getContent()).isEqualTo("ls -la");
        assertThat(saved.getCreatedAt()).isNotNull();
    }

    @Test
    @DisplayName("会话行锁未命中时不分配序号、不插入命令")
    void recordCommand_missingSessionStopsSequenceAllocation() {
        when(commandMapper.lockById(404L)).thenReturn(0);

        assertThatThrownBy(() -> service.recordCommand(404L, "pwd"))
                .isInstanceOf(BusinessException.class)
                .satisfies(error -> assertThat(((BusinessException) error).getCode())
                        .isEqualTo(ApiCode.NOT_FOUND));

        verify(commandMapper).lockById(404L);
        verify(commandMapper, never()).nextSequence(any());
        verify(commandMapper, never()).insert(any(PracticeCommand.class));
        verifyNoMoreInteractions(commandMapper);
    }

    @Test
    @DisplayName("命令 Mapper XML 使用会话 FOR UPDATE 与 COALESCE(MAX(seq),0)+1")
    void commandMapperSql_locksSessionAndAllocatesFromMaximum() throws IOException {
        Configuration configuration = new Configuration();
        Path xml = Path.of("src/main/resources/mapper/PracticeCommandMapper.xml");
        try (InputStream in = Files.newInputStream(xml)) {
            new XMLMapperBuilder(in, configuration, xml.toString(),
                    configuration.getSqlFragments()).parse();
        }
        String namespace = "io.github.kevin.codify.mapper.PracticeCommandMapper.";
        String lockSql = configuration.getMappedStatement(namespace + "lockById")
                .getBoundSql(Map.of("sessionId", 7L)).getSql().replaceAll("\\s+", " ").trim();
        String sequenceSql = configuration.getMappedStatement(namespace + "nextSequence")
                .getBoundSql(Map.of("sessionId", 7L)).getSql().replaceAll("\\s+", " ").trim();

        assertThat(lockSql).contains("FROM practice_session", "WHERE id = ?", "FOR UPDATE");
        assertThat(sequenceSql).contains(
                "SELECT COALESCE(MAX(seq), 0) + 1 AS seq",
                "FROM practice_command", "WHERE session_id = ?");
        assertThat(sequenceSql).doesNotContain("COUNT", "FOR UPDATE", "${");
    }

    @Test
    @DisplayName("cmd=0, dur=0 → 基础分 60，status=SCORED，ruleVersion=v1")
    void score_zeroCommands_isBase() {
        PracticeSession s = onGoing(1L, null); // startTime=null → durationSec=0
        when(sessionMapper.selectById(1L)).thenReturn(s);
        when(commandMapper.selectCount(any())).thenReturn(0L);

        service.finishSession(1L);

        ArgumentCaptor<PracticeSession> cap = ArgumentCaptor.forClass(PracticeSession.class);
        verify(sessionMapper).updateById(cap.capture());
        PracticeSession saved = cap.getValue();
        assertThat(saved.getScore()).isEqualTo(60);
        assertThat(saved.getStatus()).isEqualTo("SCORED");
        assertThat(saved.getRuleVersion()).isEqualTo("v1");
    }

    @Test
    @DisplayName("cmd=20, dur 很大 → 封顶 100")
    void score_cappedAt100() {
        PracticeSession s = onGoing(2L, LocalDateTime.now().minusSeconds(100000));
        when(sessionMapper.selectById(2L)).thenReturn(s);
        when(commandMapper.selectCount(any())).thenReturn(20L);

        service.finishSession(2L);

        ArgumentCaptor<PracticeSession> cap = ArgumentCaptor.forClass(PracticeSession.class);
        verify(sessionMapper).updateById(cap.capture());
        assertThat(cap.getValue().getScore()).isEqualTo(100);
    }

    @Test
    @DisplayName("公式一致性：score == min(100, 60 + cmd*2 + min(20, dur/30))")
    void score_formula_consistent() {
        PracticeSession s = onGoing(3L, LocalDateTime.now().minusSeconds(90));
        when(sessionMapper.selectById(3L)).thenReturn(s);
        when(commandMapper.selectCount(any())).thenReturn(5L);

        service.finishSession(3L);

        ArgumentCaptor<PracticeSession> cap = ArgumentCaptor.forClass(PracticeSession.class);
        verify(sessionMapper).updateById(cap.capture());
        PracticeSession saved = cap.getValue();
        int expected = Math.min(
                100,
                60 + 5 * 2 + Math.min(20, (int) (saved.getDurationSec() / 30)));
        assertThat(saved.getScore()).isEqualTo(expected);
    }

    @Test
    @DisplayName("SCORED 状态幂等：重复 finish 不重复加分（updateById 仅调用一次）")
    void scored_isIdempotent() {
        // 同一可变对象两次返回：首次 finish 后 status 变 SCORED，第二次应提前返回
        PracticeSession s = onGoing(4L, LocalDateTime.now().minusSeconds(10));
        when(sessionMapper.selectById(4L)).thenReturn(s);
        when(commandMapper.selectCount(any())).thenReturn(3L);

        service.finishSession(4L);
        service.finishSession(4L);

        verify(sessionMapper, times(1)).updateById(any(PracticeSession.class));
        assertThat(s.getStatus()).isEqualTo("SCORED");
    }
}
