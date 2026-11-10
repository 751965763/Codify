package io.github.kevin.shellforge.service.impl;

import io.github.kevin.shellforge.entity.User;
import io.github.kevin.shellforge.mapper.ExamRecordMapper;
import io.github.kevin.shellforge.mapper.PracticeCommandMapper;
import io.github.kevin.shellforge.mapper.PracticeSessionMapper;
import io.github.kevin.shellforge.mapper.UserMapper;
import io.github.kevin.shellforge.web.vo.RankVO;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 排行榜聚合单元测试（领域 5：排名聚合 — 排名映射与稠密排名）。
 *
 * <p>V13 口径统一：以 Mockito 桩接 {@link ExamRecordMapper#rankList()}（返回已按
 * {@code SUM(COALESCE(manual_score, score))} 降序聚合的 {@link RankVO}）与
 * {@code UserMapper.selectList(null)}（补全用户名），不触达数据库。验证 service 层：
 * <ul>
 *   <li>保持总分降序（SQL 已 ORDER BY totalScore DESC，service 不重排）；</li>
 *   <li>按总分降序做<b>稠密排名</b>（并列同名次，下一名次自增）；</li>
 *   <li>将 userId 映射为 username。</li>
 * </ul>
 *
 * <p>注：真实得分聚合（{@code SELECT user_id, COUNT(*), SUM(COALESCE(manual_score, score))
 * FROM exam_record WHERE exam_answer_id IS NULL ... GROUP BY user_id}）由 Mapper 注解 SQL 完成，
 * 属 DB 侧逻辑，需靠集成测试/手动验证；本测试覆盖 service 侧的排名计算、并列处理与
 * RankVO 映射/补全逻辑。旧口径 {@link PracticeSessionMapper#rankList()} 已不再供排行榜使用。
 */
@DisplayName("PracticeServiceImpl 排名聚合（稠密排名 + 用户名补全，V13 exam_record 口径）")
class RankAggregationTest {

    private final PracticeSessionMapper sessionMapper = mock(PracticeSessionMapper.class);
    private final PracticeCommandMapper commandMapper = mock(PracticeCommandMapper.class);
    private final UserMapper userMapper = mock(UserMapper.class);
    private final ExamRecordMapper examRecordMapper = mock(ExamRecordMapper.class);
    private final PracticeServiceImpl service =
            new PracticeServiceImpl(sessionMapper, commandMapper, userMapper, examRecordMapper);

    private RankVO vo(Long userId, Long sessionCount, Long totalScore) {
        RankVO v = new RankVO();
        v.setUserId(userId);
        v.setSessionCount(sessionCount);
        v.setTotalScore(totalScore);
        return v;
    }

    private User user(Long id, String name) {
        User u = new User();
        u.setId(id);
        u.setUsername(name);
        return u;
    }

    @Test
    @DisplayName("按总分降序、并列稠密排名、补全用户名")
    void rankList_ordersAndDenseRank() {
        when(examRecordMapper.rankList()).thenReturn(List.of(
                vo(1L, 3L, 300L),
                vo(3L, 2L, 300L),
                vo(2L, 1L, 100L)));
        when(userMapper.selectList(isNull())).thenReturn(List.of(
                user(1L, "alice"), user(2L, "bob"), user(3L, "carol")));

        List<RankVO> list = service.rankList();

        assertThat(list).hasSize(3);
        // 第 1 名：user1，总分 300
        assertThat(list.get(0).getUserId()).isEqualTo(1L);
        assertThat(list.get(0).getTotalScore()).isEqualTo(300L);
        assertThat(list.get(0).getRank()).isEqualTo(1);
        assertThat(list.get(0).getUsername()).isEqualTo("alice");
        // 第 2 名：user3，总分 300（并列第一）
        assertThat(list.get(1).getUserId()).isEqualTo(3L);
        assertThat(list.get(1).getTotalScore()).isEqualTo(300L);
        assertThat(list.get(1).getRank()).isEqualTo(1);
        assertThat(list.get(1).getUsername()).isEqualTo("carol");
        // 第 3 名：user2，总分 100（名次自增为 2）
        assertThat(list.get(2).getUserId()).isEqualTo(2L);
        assertThat(list.get(2).getTotalScore()).isEqualTo(100L);
        assertThat(list.get(2).getRank()).isEqualTo(2);
        assertThat(list.get(2).getUsername()).isEqualTo("bob");

        verify(examRecordMapper).rankList();
        verify(userMapper).selectList(isNull());
    }

    @Test
    @DisplayName("总分唯一时排名严格递减 1,2,3")
    void rankList_strictDescending() {
        when(examRecordMapper.rankList()).thenReturn(List.of(
                vo(1L, 1L, 500L), vo(2L, 1L, 300L), vo(3L, 1L, 100L)));
        when(userMapper.selectList(isNull())).thenReturn(List.of(
                user(1L, "a"), user(2L, "b"), user(3L, "c")));

        List<RankVO> list = service.rankList();
        assertThat(list.stream().map(RankVO::getRank).toList()).containsExactly(1, 2, 3);
    }
}
