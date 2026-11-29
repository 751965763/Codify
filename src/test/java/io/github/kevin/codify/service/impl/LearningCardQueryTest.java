package io.github.kevin.codify.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.github.kevin.codify.common.PageResult;
import io.github.kevin.codify.converter.LearningCardConvertMapper;
import io.github.kevin.codify.entity.LearningCard;
import io.github.kevin.codify.mapper.CardKnowledgePointMapper;
import io.github.kevin.codify.mapper.LearningCardMapper;
import io.github.kevin.codify.mapper.LearningRecordMapper;
import io.github.kevin.codify.mapper.projection.CardKnowledgeProjection;
import io.github.kevin.codify.mapper.projection.LearningCardDetailProjection;
import io.github.kevin.codify.web.dto.resp.LearningCardDTO;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

@DisplayName("学习卡片 SQL 查询")
class LearningCardQueryTest {

    private final LearningCardMapper cardMapper = mock(LearningCardMapper.class);
    private final CardKnowledgePointMapper linkMapper = mock(CardKnowledgePointMapper.class);
    private final LearningRecordMapper recordMapper = mock(LearningRecordMapper.class);
    private final LearningCardConvertMapper converter = Mappers.getMapper(LearningCardConvertMapper.class);
    private final LearningCardServiceImpl service = new LearningCardServiceImpl(
            cardMapper, linkMapper, recordMapper, converter);

    @Test
    @DisplayName("知识点筛选在分页 SQL 内完成且服务层钳制 100 条")
    void pageFiltersKnowledgePointInSqlAndCapsSize() {
        Page<LearningCardDetailProjection> source = new Page<>(1, 100, 101);
        source.setRecords(List.of(detail(7L, "卡片", "章节", "DONE", 30)));
        when(cardMapper.selectCardPage(any(), eq(8L), eq(9L), eq("EASY"), eq("tag"), eq(3L)))
                .thenReturn(source);
        when(cardMapper.selectKnowledgePointsByCardIds(List.of(7L))).thenReturn(List.of(
                new CardKnowledgeProjection(7L, 11L, "知识点")));

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::isLogin).thenReturn(true);
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(8L);

            PageResult<LearningCardDTO> result = service.page(9L, "EASY", "tag", 3L, 0, 500);

            assertThat(result.current()).isEqualTo(1);
            assertThat(result.size()).isEqualTo(100);
            assertThat(result.total()).isEqualTo(101);
            assertThat(result.records()).singleElement().satisfies(card -> {
                assertThat(card.getChapterName()).isEqualTo("章节");
                assertThat(card.getLearningStatus()).isEqualTo("DONE");
                assertThat(card.getKnowledgePointIds()).containsExactly(11L);
                assertThat(card.getKnowledgePointNames()).containsExactly("知识点");
            });
        }
        ArgumentCaptor<IPage<LearningCardDetailProjection>> pageCaptor = ArgumentCaptor.forClass(IPage.class);
        verify(cardMapper).selectCardPage(pageCaptor.capture(), eq(8L), eq(9L), eq("EASY"), eq("tag"), eq(3L));
        assertThat(pageCaptor.getValue().getCurrent()).isEqualTo(1);
        assertThat(pageCaptor.getValue().getSize()).isEqualTo(100);
        verifyNoInteractions(linkMapper);
    }

    @Test
    @DisplayName("实体列表通过一次详情投影和一次知识点关联查询补充字段")
    void entityListUsesJoinedDetailsAndKeepsOrder() {
        LearningCard second = card(2L);
        LearningCard first = card(1L);
        when(cardMapper.selectDetailsByIds(List.of(2L, 1L), 8L)).thenReturn(List.of(
                detail(1L, "第一张", "章节一", null, null),
                detail(2L, "第二张", "章节二", "LEARNING", 20)));
        when(cardMapper.selectKnowledgePointsByCardIds(List.of(2L, 1L))).thenReturn(List.of());

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::isLogin).thenReturn(true);
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(8L);

            List<LearningCardDTO> result = service.toDTOList(List.of(second, first));

            assertThat(result).extracting(LearningCardDTO::getId).containsExactly(2L, 1L);
            assertThat(result).extracting(LearningCardDTO::getChapterName).containsExactly("章节二", "章节一");
        }
        verify(cardMapper).selectDetailsByIds(List.of(2L, 1L), 8L);
        verify(cardMapper).selectKnowledgePointsByCardIds(List.of(2L, 1L));
        verifyNoInteractions(linkMapper, recordMapper);
    }

    private LearningCard card(Long id) {
        LearningCard card = new LearningCard();
        card.setId(id);
        return card;
    }

    private LearningCardDetailProjection detail(Long id, String title, String chapterName,
                                                String status, Integer duration) {
        return new LearningCardDetailProjection(id, title, "content", "EASY", null, null,
                1, 3L, 60, 1L, null, null, chapterName, status, duration, null);
    }
}
