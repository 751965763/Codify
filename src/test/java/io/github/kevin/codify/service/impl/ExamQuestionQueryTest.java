package io.github.kevin.codify.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.entity.ExamQuestion;
import io.github.kevin.codify.entity.ExamQuestionOrg;
import io.github.kevin.codify.entity.User;
import io.github.kevin.codify.mapper.ExamQuestionMapper;
import io.github.kevin.codify.mapper.ExamQuestionOrgMapper;
import io.github.kevin.codify.mapper.ExamQuestionRefMapper;
import io.github.kevin.codify.mapper.UserMapper;
import io.github.kevin.codify.mapper.projection.ExamQuestionProjection.ChapterRow;
import io.github.kevin.codify.mapper.projection.ExamQuestionProjection.OrgRow;
import io.github.kevin.codify.mapper.projection.ExamQuestionProjection.QuestionRow;
import io.github.kevin.codify.web.vo.ExamChapterVO;
import io.github.kevin.codify.web.dto.req.ExamQuestionCreateRequest;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

@DisplayName("题目查询聚合、权限与 DTO enrichment")
class ExamQuestionQueryTest {

    private final ExamQuestionMapper questionMapper = mock(ExamQuestionMapper.class);
    private final ExamQuestionOrgMapper orgMapper = mock(ExamQuestionOrgMapper.class);
    private final UserMapper userMapper = mock(UserMapper.class);
    private final ExamQuestionServiceImpl service = new ExamQuestionServiceImpl(
            questionMapper, orgMapper, userMapper, mock(ExamQuestionRefMapper.class));

    @Test
    @DisplayName("新增题目持久化名称并返回组织关联")
    void createPersistsQuestionNameAndOrganizationLinks() {
        when(questionMapper.insert(any(ExamQuestion.class))).thenAnswer(invocation -> {
            ExamQuestion entity = invocation.getArgument(0);
            entity.setId(42L);
            return 1;
        });
        QuestionRow row = question(42L, 8L, "reference-answer", null);
        row.setName("Linux 基础练习");
        row.setTitle("查看当前目录");
        row.setDifficulty("EASY");
        row.setScore(100);
        row.setSuggestedDuration(30);
        when(questionMapper.selectQuestionRowsByIds(List.of(42L))).thenReturn(List.of(row));
        when(questionMapper.selectOrgsByQuestionIds(List.of(42L))).thenReturn(List.of(org(42L, 9L)));

        ExamQuestionCreateRequest request = new ExamQuestionCreateRequest();
        request.setName("Linux 基础练习");
        request.setTitle("查看当前目录");
        request.setReferenceAnswer("reference-answer");
        request.setDifficulty("EASY");
        request.setScore(100);
        request.setSuggestedDuration(30);
        request.setIsOnline(true);
        request.setChapterId(8L);
        request.setOrgIds(List.of(9L));

        try (MockedStatic<StpUtil> mockedStp = login(stp -> {})) {
            var result = service.create(request);

            assertThat(result.getName()).isEqualTo("Linux 基础练习");
            assertThat(result.getOrgIds()).containsExactly(9L);
        }
        ArgumentCaptor<ExamQuestion> inserted = ArgumentCaptor.forClass(ExamQuestion.class);
        verify(questionMapper).insert((ExamQuestion) inserted.capture());
        assertThat(inserted.getValue().getName()).isEqualTo("Linux 基础练习");
        assertThat(inserted.getValue().getTitle()).isEqualTo("查看当前目录");
        assertThat(inserted.getValue().getCreatedBy()).isEqualTo(7L);
        verify(orgMapper).delete(any());
        verify(orgMapper).insert(any(ExamQuestionOrg.class));
    }

    @Test
    @DisplayName("管理分页限制 100 条并只批量补充当前页组织 ID")
    void pageUsesPagedProjectionAndBatchOrgEnrichment() {
        QuestionRow row = question(3L, 8L, "参考答案", "客观题内容");
        Page<QuestionRow> rows = new Page<>(2, 100, 120);
        rows.setRecords(List.of(row));
        when(questionMapper.selectQuestionPage(any(), any(), any(), any(), any(), any()))
                .thenReturn(rows);
        when(questionMapper.selectOrgsByQuestionIds(List.of(3L)))
                .thenReturn(List.of(org(3L, 9L), org(3L, 10L)));

        try (MockedStatic<StpUtil> mockedStp = manager(stp -> stp.when(
                () -> StpUtil.hasPermission("exam:question:list")).thenReturn(true))) {
            var result = service.page("网络", "EASY", true, 8L, "HANDS_ON", 2, 999);

            assertThat(result.current()).isEqualTo(2);
            assertThat(result.size()).isEqualTo(100);
            assertThat(result.total()).isEqualTo(120);
            assertThat(result.records()).singleElement().satisfies(dto -> {
                assertThat(dto.getChapterName()).isEqualTo("章节8");
                assertThat(dto.getOrgIds()).containsExactly(9L, 10L);
                assertThat(dto.getReferenceAnswer()).isEqualTo("参考答案");
                assertThat(dto.getObjectiveContent()).isEqualTo("客观题内容");
            });
        }
        ArgumentCaptor<Page<QuestionRow>> page = ArgumentCaptor.forClass(Page.class);
        verify(questionMapper).selectQuestionPage(page.capture(), any(), any(), any(), any(), any());
        assertThat(page.getValue().getCurrent()).isEqualTo(2);
        assertThat(page.getValue().getSize()).isEqualTo(100);
        verify(questionMapper).selectOrgsByQuestionIds(List.of(3L));
        verifyNoInteractions(orgMapper, userMapper);
    }

    @Test
    @DisplayName("管理分页缺少题目权限或权限解析异常时拒绝查询")
    void managementPageFailsClosedBeforeQuery() {
        try (MockedStatic<StpUtil> mockedStp = login(stp ->
                stp.when(() -> StpUtil.hasPermission("exam:question:list")).thenReturn(false))) {
            assertThatThrownBy(() -> service.page(null, null, null, null, null, 1, 20))
                    .isInstanceOf(BusinessException.class);
        }
        try (MockedStatic<StpUtil> mockedStp = login(stp -> stp.when(
                () -> StpUtil.hasPermission("exam:question:list"))
                .thenThrow(new IllegalStateException("permission unavailable")))) {
            assertThatThrownBy(() -> service.page(null, null, null, null, null, 1, 20))
                    .isInstanceOf(BusinessException.class).hasMessageContaining("权限校验失败");
        }
        verifyNoInteractions(questionMapper, orgMapper, userMapper);
    }

    @Test
    @DisplayName("学生上线列表保留 SQL 可见范围并剥离答案")
    void studentListUsesSqlScopeAndStripsAnswers() {
        when(userMapper.selectById(7L)).thenReturn(user(9L));
        when(questionMapper.selectOnlineQuestions(7L, 9L))
                .thenReturn(List.of(question(1L, null, "答案", "correctKeys")));
        when(questionMapper.selectOrgsByQuestionIds(List.of(1L))).thenReturn(List.of());

        try (MockedStatic<StpUtil> mockedStp = login(stp -> {
            stp.when(() -> StpUtil.hasPermission("exam:list")).thenReturn(true);
            stp.when(() -> StpUtil.hasPermission("exam:question:list")).thenReturn(false);
        })) {
            var result = service.listOnline();

            assertThat(result).singleElement().satisfies(dto -> {
                assertThat(dto.getReferenceAnswer()).isNull();
                assertThat(dto.getObjectiveContent()).isNull();
                assertThat(dto.getQuestionType()).isEqualTo("HANDS_ON");
            });
        }
        verify(questionMapper).selectOnlineQuestions(7L, 9L);
        verify(questionMapper, never()).selectCount(any());
        verifyNoInteractions(orgMapper);
    }

    @Test
    @DisplayName("无练习权限或身份解析失败均在查询前 fail-close")
    void onlineReadersFailClosedBeforeDatabaseAccess() {
        try (MockedStatic<StpUtil> mockedStp = login(stp ->
                stp.when(() -> StpUtil.hasPermission("exam:list")).thenReturn(false))) {
            assertThatThrownBy(service::listOnline).isInstanceOf(BusinessException.class);
        }
        try (MockedStatic<StpUtil> mockedStp = login(stp -> {
            stp.when(() -> StpUtil.hasPermission("exam:list")).thenReturn(true);
            stp.when(StpUtil::getLoginIdAsLong).thenThrow(new IllegalStateException("invalid token"));
        })) {
            assertThatThrownBy(service::listOnlineByChapter).isInstanceOf(BusinessException.class);
        }
        verifyNoInteractions(questionMapper, orgMapper, userMapper);
    }

    @Test
    @DisplayName("章节总数、完成数、解锁和未分类直接采用 SQL 聚合结果")
    void chapterListPreservesSqlAggregatesAndUnclassifiedGroup() {
        ChapterRow first = chapter("chapter:1", 1L, "第一章", 1, 0, 0, true, List.of());
        ChapterRow second = chapter("chapter:2", 2L, "第二章", 2, 5, 5, true,
                List.of(question(2L, 2L, "答案", null)));
        ChapterRow unclassified = chapter("unclassified", null, "未分类", Integer.MAX_VALUE,
                1, 0, true, List.of(question(4L, 99L, "答案", null)));
        when(userMapper.selectById(7L)).thenReturn(user(9L));
        when(questionMapper.selectOnlineChapterQuestions(7L, 9L))
                .thenReturn(List.of(first, second, unclassified));
        when(questionMapper.selectOrgsByQuestionIds(anyList())).thenReturn(List.of(org(2L, 9L)));

        try (MockedStatic<StpUtil> mockedStp = manager(stp -> {
            stp.when(() -> StpUtil.hasPermission("exam:list")).thenReturn(true);
            stp.when(() -> StpUtil.hasPermission("exam:question:list")).thenReturn(true);
        })) {
            List<ExamChapterVO> result = service.listOnlineByChapter();

            assertThat(result).extracting(ExamChapterVO::getChapterName)
                    .containsExactly("第一章", "第二章", "未分类");
            assertThat(result.get(0).getTotalQuestions()).isZero();
            assertThat(result.get(0).getQuestions()).isEmpty();
            assertThat(result.get(1).getTotalQuestions()).isEqualTo(5);
            assertThat(result.get(1).getCompletedQuestions()).isEqualTo(5);
            assertThat(result.get(1).getUnlocked()).isTrue();
            assertThat(result.get(1).getQuestions().getFirst().getOrgIds()).containsExactly(9L);
            assertThat(result.get(2).getChapterId()).isNull();
            assertThat(result.get(2).getUnlocked()).isTrue();
        }
        verify(questionMapper).selectOnlineChapterQuestions(7L, 9L);
        verify(questionMapper, never()).selectList(any());
    }

    @Test
    @DisplayName("练习详情保持上线、可见性和章节名校验")
    void practiceViewRejectsInvisibleQuestionAndKeepsChapterName() {
        when(userMapper.selectById(7L)).thenReturn(user(9L));
        QuestionRow row = question(3L, 8L, "答案", null);
        row.setIsOnline(true);
        row.setVisible(false);
        when(questionMapper.selectPracticeQuestion(3L, 7L, 9L)).thenReturn(row);

        try (MockedStatic<StpUtil> mockedStp = login(stp ->
                stp.when(() -> StpUtil.hasPermission("exam:practice")).thenReturn(true))) {
            assertThatThrownBy(() -> service.practiceView(3L))
                    .isInstanceOf(BusinessException.class).hasMessageContaining("无权查看");
        }

        row.setVisible(true);
        try (MockedStatic<StpUtil> mockedStp = login(stp ->
                stp.when(() -> StpUtil.hasPermission("exam:practice")).thenReturn(true))) {
            var dto = service.practiceView(3L);
            assertThat(dto.chapterName()).isEqualTo("章节8");
            assertThat(dto.title()).isEqualTo("题目3");
        }
    }

    @Test
    @DisplayName("超过 500 题的列表按批补充组织，不逐题查询")
    void largeResultSetUsesBoundedBatchEnrichment() {
        List<QuestionRow> rows = new ArrayList<>();
        for (long id = 1; id <= 501; id++) {
            rows.add(question(id, null, "答案", null));
        }
        when(userMapper.selectById(7L)).thenReturn(user(9L));
        when(questionMapper.selectOnlineQuestions(7L, 9L)).thenReturn(rows);
        when(questionMapper.selectOrgsByQuestionIds(anyList())).thenReturn(List.of());

        try (MockedStatic<StpUtil> mockedStp = manager(stp ->
                stp.when(() -> StpUtil.hasPermission("exam:list")).thenReturn(true))) {
            assertThat(service.listOnline()).hasSize(501);
        }
        ArgumentCaptor<List<Long>> batches = ArgumentCaptor.forClass(List.class);
        verify(questionMapper, org.mockito.Mockito.times(2))
                .selectOrgsByQuestionIds(batches.capture());
        assertThat(batches.getAllValues()).extracting(List::size).containsExactly(500, 1);
    }

    private MockedStatic<StpUtil> login(java.util.function.Consumer<MockedStatic<StpUtil>> setup) {
        MockedStatic<StpUtil> stp = mockStatic(StpUtil.class);
        stp.when(StpUtil::isLogin).thenReturn(true);
        stp.when(StpUtil::getLoginIdAsLong).thenReturn(7L);
        setup.accept(stp);
        return stp;
    }

    private MockedStatic<StpUtil> manager(java.util.function.Consumer<MockedStatic<StpUtil>> setup) {
        return login(setup);
    }

    private QuestionRow question(Long id, Long chapterId, String answer, String objective) {
        QuestionRow row = new QuestionRow();
        row.setId(id);
        row.setTitle("题目" + id);
        row.setName("任务" + id);
        row.setReferenceAnswer(answer);
        row.setObjectiveContent(objective);
        row.setChapterId(chapterId);
        row.setChapterName(chapterId == null ? null : "章节" + chapterId);
        row.setIsOnline(true);
        return row;
    }

    private ChapterRow chapter(String key, Long id, String name, Integer sort,
            Integer total, Integer completed, Boolean unlocked, List<QuestionRow> questions) {
        ChapterRow row = new ChapterRow();
        row.setGroupKey(key);
        row.setChapterId(id);
        row.setChapterName(name);
        row.setSort(sort);
        row.setTotalQuestions(total);
        row.setCompletedQuestions(completed);
        row.setUnlocked(unlocked);
        row.setQuestions(new ArrayList<>(questions));
        return row;
    }

    private OrgRow org(Long questionId, Long orgId) {
        OrgRow row = new OrgRow();
        row.setQuestionId(questionId);
        row.setOrgId(orgId);
        return row;
    }

    private User user(Long orgId) {
        User user = new User();
        user.setOrgId(orgId);
        return user;
    }
}
