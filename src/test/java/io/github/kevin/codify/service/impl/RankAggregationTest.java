package io.github.kevin.codify.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import io.github.kevin.codify.mapper.ExamRecordMapper;
import io.github.kevin.codify.mapper.PracticeCommandMapper;
import io.github.kevin.codify.mapper.PracticeSessionMapper;
import io.github.kevin.codify.mapper.projection.RankPO;
import io.github.kevin.codify.web.vo.RankVO;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 排行榜规则聚焦测试：SQL 在聚合结果上做稠密排名并 JOIN 用户，Service 只映射 DTO。
 */
@DisplayName("PracticeServiceImpl 排行榜（SQL 稠密排名 + 用户投影）")
class RankAggregationTest {

    private final PracticeSessionMapper sessionMapper = mock(PracticeSessionMapper.class);
    private final PracticeCommandMapper commandMapper = mock(PracticeCommandMapper.class);
    private final ExamRecordMapper examRecordMapper = mock(ExamRecordMapper.class);
    private final PracticeServiceImpl service =
            new PracticeServiceImpl(sessionMapper, commandMapper, examRecordMapper);

    private RankPO po(Long userId, String username, String nickname,
                      Long sessionCount, Long totalScore, Integer rank) {
        RankPO value = new RankPO();
        value.setUserId(userId);
        value.setUsername(username);
        value.setNickname(nickname);
        value.setSessionCount(sessionCount);
        value.setTotalScore(totalScore);
        value.setRank(rank);
        return value;
    }

    @Test
    @DisplayName("全榜直接映射 SQL 返回的并列稠密排名与用户信息，不再计算或查用户")
    void rankList_mapsDatabaseRankAndUserProjection() {
        when(examRecordMapper.rankList()).thenReturn(List.of(
                po(1L, "alice", "Alice", 3L, 300L, 1),
                po(3L, "carol", "", 2L, 300L, 1),
                po(2L, "bob", null, 1L, 100L, 2)));

        List<RankVO> list = service.rankList();

        assertThat(list).extracting(RankVO::getUserId).containsExactly(1L, 3L, 2L);
        assertThat(list).extracting(RankVO::getRank).containsExactly(1, 1, 2);
        assertThat(list).extracting(RankVO::getTotalScore).containsExactly(300L, 300L, 100L);
        assertThat(list).extracting(RankVO::getSessionCount).containsExactly(3L, 2L, 1L);
        assertThat(list).extracting(RankVO::getUsername).containsExactly("alice", "carol", "bob");
        assertThat(list).extracting(RankVO::getNickname).containsExactly("Alice", "", null);
        verify(examRecordMapper).rankList();
        verifyNoMoreInteractions(examRecordMapper);
    }

    @Test
    @DisplayName("rankTop 保留 1..100 限量语义，空榜直接返回")
    void rankTop_delegatesLimitAfterWindowRanking() {
        when(examRecordMapper.rankTop(100)).thenReturn(List.of(
                po(1L, "a", "A", 2L, 200L, 1)));

        assertThat(service.rankTop(500)).singleElement().satisfies(row -> {
            assertThat(row.getRank()).isEqualTo(1);
            assertThat(row.getUsername()).isEqualTo("a");
            assertThat(row.getNickname()).isEqualTo("A");
        });
        when(examRecordMapper.rankTop(1)).thenReturn(List.of());
        assertThat(service.rankTop(0)).isEmpty();

        verify(examRecordMapper).rankTop(100);
        verify(examRecordMapper).rankTop(1);
        verifyNoMoreInteractions(examRecordMapper);
    }

    @Test
    @DisplayName("全榜 SQL 在聚合结果上 DENSE_RANK，JOIN 用户且不限制行数")
    void rankListSql_ranksAggregationAndJoinsUser() throws IOException {
        String sql = rankSql("rankList", Map.of());

        assertThat(sql).contains(
                "SUM(COALESCE(r.manual_score, r.score)) AS totalScore",
                "GROUP BY r.user_id",
                "DENSE_RANK() OVER (ORDER BY aggregated.totalScore DESC) AS rank",
                "JOIN `user` u ON u.id = ranked.userId",
                "u.username AS username",
                "COALESCE(u.nickname, '') AS nickname",
                "ORDER BY totalScore DESC, rank ASC, userId ASC");
        assertThat(sql).doesNotContain("LIMIT", "${");
    }

    @Test
    @DisplayName("rankTop SQL 在窗口排名和用户 JOIN 完成后 LIMIT，并使用绑定参数")
    void rankTopSql_limitsAfterWindowRanking() throws IOException {
        String sql = rankSql("rankTop", Map.of("limit", 5));

        assertThat(sql).contains(
                "DENSE_RANK() OVER (ORDER BY aggregated.totalScore DESC) AS rank",
                "JOIN `user` u ON u.id = ranked.userId",
                "LIMIT ?");
        assertThat(sql.indexOf("DENSE_RANK()"))
                .isLessThan(sql.indexOf("JOIN `user`"))
                .isLessThan(sql.indexOf("LIMIT ?"));
        assertThat(sql).doesNotContain("${");
    }

    private String rankSql(String statementId, Map<String, Object> parameters) throws IOException {
        Configuration configuration = new Configuration();
        Path xml = Path.of("src/main/resources/mapper/ExamRecordMapper.xml");
        try (InputStream in = Files.newInputStream(xml)) {
            new XMLMapperBuilder(in, configuration, xml.toString(),
                    configuration.getSqlFragments()).parse();
        }
        return configuration.getMappedStatement(
                        "io.github.kevin.codify.mapper.ExamRecordMapper." + statementId)
                .getBoundSql(parameters).getSql().replaceAll("\\s+", " ").trim();
    }
}
