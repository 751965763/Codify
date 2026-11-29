package io.github.kevin.codify.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import io.github.kevin.codify.mapper.ChapterMapper;
import io.github.kevin.codify.mapper.projection.ChapterProgressProjection.ChapterProgressRow;
import io.github.kevin.codify.mapper.projection.ChapterProgressProjection.GlobalProgressRow;
import io.github.kevin.codify.service.ProgressService;
import io.github.kevin.codify.web.vo.ChapterProgressVO;
import io.github.kevin.codify.web.vo.GlobalProgressVO;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("章节进度 SQL 投影映射")
class ProgressServiceImplTest {

    private final ChapterMapper chapterMapper = mock(ChapterMapper.class);
    private final ProgressServiceImpl service = new ProgressServiceImpl(chapterMapper);

    @Test
    @DisplayName("正常映射 SQL 计数、解锁态与四舍五入百分比")
    void mapsChapterProjections() {
        when(chapterMapper.selectChapterProgress(7L)).thenReturn(List.of(
                row(10L, "第一章", 1, 3, 2, true),
                row(20L, "第二章", 2, 4, 3, false)));

        List<ChapterProgressVO> result = service.chapterProgress(7L);

        assertThat(result).hasSize(2);
        assertThat(result.getFirst()).satisfies(chapter -> {
            assertThat(chapter.getChapterId()).isEqualTo(10L);
            assertThat(chapter.getChapterName()).isEqualTo("第一章");
            assertThat(chapter.getSort()).isEqualTo(1);
            assertThat(chapter.getTotalCards()).isEqualTo(3);
            assertThat(chapter.getDoneCards()).isEqualTo(2);
            assertThat(chapter.getPercent()).isEqualTo(67);
            assertThat(chapter.getUnlocked()).isTrue();
        });
        assertThat(result.get(1)).satisfies(chapter -> {
            assertThat(chapter.getChapterId()).isEqualTo(20L);
            assertThat(chapter.getTotalCards()).isEqualTo(4);
            assertThat(chapter.getDoneCards()).isEqualTo(3);
            assertThat(chapter.getPercent()).isEqualTo(75);
            assertThat(chapter.getUnlocked()).isFalse();
        });
        verify(chapterMapper).selectChapterProgress(7L);
        verifyNoMoreInteractions(chapterMapper);
    }

    @Test
    @DisplayName("保留零卡片章节，空章不解锁下一章")
    void keepsEmptyChapterAndBlocksFollowingChapter() {
        when(chapterMapper.selectChapterProgress(7L)).thenReturn(List.of(
                row(10L, "空章", 1, 0, 0, true),
                row(20L, "后续章", 2, 2, 2, false)));

        List<ChapterProgressVO> result = service.chapterProgress(7L);

        assertThat(result).hasSize(2);
        assertThat(result.getFirst().getTotalCards()).isZero();
        assertThat(result.getFirst().getDoneCards()).isZero();
        assertThat(result.getFirst().getPercent()).isZero();
        assertThat(result.getFirst().getUnlocked()).isTrue();
        assertThat(result.get(1).getUnlocked()).isFalse();
    }

    @Test
    @DisplayName("前一章未全部完成时，下一章保持未解锁")
    void doesNotUnlockChapterWhenPreviousChapterIsIncomplete() {
        when(chapterMapper.selectChapterProgress(7L)).thenReturn(List.of(
                row(10L, "第一章", 1, 2, 1, true),
                row(20L, "第二章", 2, 2, 2, false)));

        List<ChapterProgressVO> result = service.chapterProgress(7L);

        assertThat(result.getFirst().getUnlocked()).isTrue();
        assertThat(result.get(1).getDoneCards()).isEqualTo(2);
        assertThat(result.get(1).getUnlocked()).isFalse();
    }

    @Test
    @DisplayName("没有启用章节时返回空列表")
    void returnsEmptyListWhenThereAreNoChapters() {
        when(chapterMapper.selectChapterProgress(7L)).thenReturn(List.of());

        assertThat(service.chapterProgress(7L)).isEmpty();
    }

    @Test
    @DisplayName("章节进度查询与分页无关，一次返回全部章节")
    void chapterProgressDoesNotAcceptPagination() throws NoSuchMethodException {
        assertThat(ProgressService.class.getMethod("chapterProgress", Long.class).getParameterTypes())
                .containsExactly(Long.class);
        assertThat(ChapterMapper.class.getMethod("selectChapterProgress", Long.class).getParameterTypes())
                .containsExactly(Long.class);
        when(chapterMapper.selectChapterProgress(7L)).thenReturn(List.of(
                row(10L, "第一章", 1, 1, 1, true),
                row(20L, "第二章", 2, 1, 1, true),
                row(30L, "第三章", 3, 1, 0, true)));

        assertThat(service.chapterProgress(7L)).hasSize(3);
        verify(chapterMapper).selectChapterProgress(7L);
        verifyNoMoreInteractions(chapterMapper);
    }

    @Test
    @DisplayName("全局进度直接映射数据库汇总，不在 Java 重新统计章节或卡片")
    void mapsGlobalSqlAggregation() {
        GlobalProgressRow row = new GlobalProgressRow();
        row.setTotalCards(8L);
        row.setDoneCards(3L);
        row.setTotalChapters(3);
        row.setUnlockedChapters(2);
        when(chapterMapper.selectGlobalProgress(7L)).thenReturn(row);

        GlobalProgressVO result = service.globalProgress(7L);

        assertThat(result.getTotalCards()).isEqualTo(8);
        assertThat(result.getDoneCards()).isEqualTo(3);
        assertThat(result.getPercent()).isEqualTo(38);
        assertThat(result.getTotalChapters()).isEqualTo(3);
        assertThat(result.getUnlockedChapters()).isEqualTo(2);
        verify(chapterMapper).selectGlobalProgress(7L);
        verifyNoMoreInteractions(chapterMapper);
    }

    private ChapterProgressRow row(Long chapterId, String chapterName, int sort,
                                   int totalCards, int doneCards, boolean unlocked) {
        ChapterProgressRow row = new ChapterProgressRow();
        row.setChapterId(chapterId);
        row.setChapterName(chapterName);
        row.setSort(sort);
        row.setTotalCards(totalCards);
        row.setDoneCards(doneCards);
        row.setUnlocked(unlocked);
        return row;
    }
}
