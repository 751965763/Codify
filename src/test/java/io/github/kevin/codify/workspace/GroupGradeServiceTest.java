package io.github.kevin.codify.workspace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.entity.EduAssignment;
import io.github.kevin.codify.entity.EduGroup;
import io.github.kevin.codify.entity.EduGroupGrade;
import io.github.kevin.codify.entity.EduGroupGradeMember;
import io.github.kevin.codify.mapper.CodeSubmissionMapper;
import io.github.kevin.codify.mapper.EduGroupGradeMapper;
import io.github.kevin.codify.mapper.EduGroupGradeMemberMapper;
import io.github.kevin.codify.mapper.EduGroupMapper;
import io.github.kevin.codify.mapper.projection.GroupGradeProjection.GroupGradeMemberRow;
import io.github.kevin.codify.mapper.projection.GroupGradeProjection.GroupGradeRow;
import io.github.kevin.codify.service.CourseService;
import io.github.kevin.codify.web.dto.resp.GroupGradeDTO;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

@DisplayName("G3 小组评分：组内同分、未提交不得分、个人分不被覆盖")
class GroupGradeServiceTest {

    private static final Long COURSE = 1L;
    private static final Long ASSIGNMENT = 8L;
    private static final Long GROUP = 5L;

    private final EduGroupGradeMapper gradeMapper = mock(EduGroupGradeMapper.class);
    private final EduGroupGradeMemberMapper gradeMemberMapper = mock(EduGroupGradeMemberMapper.class);
    private final EduGroupMapper groupMapper = mock(EduGroupMapper.class);
    private final CodeSubmissionMapper submissionMapper = mock(CodeSubmissionMapper.class);
    private final AssignmentService assignmentService = mock(AssignmentService.class);
    private final CourseService courseService = mock(CourseService.class);
    private final GroupGradeService service = new GroupGradeService(gradeMapper, gradeMemberMapper,
            groupMapper, submissionMapper, assignmentService, courseService);

    @Test
    @DisplayName("小组不属于该课程时拒绝评分，且不写任何数据")
    void saveRejectsForeignGroup() {
        when(assignmentService.get(ASSIGNMENT)).thenReturn(assignment());
        EduGroup group = new EduGroup();
        group.setId(GROUP);
        group.setCourseId(2L);
        group.setStatus(1);
        when(groupMapper.selectById(GROUP)).thenReturn(group);

        assertThatThrownBy(() -> service.save(ASSIGNMENT, GROUP, 90, "ok", 2L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("小组不属于该课程");
        verify(gradeMapper, never()).insert(any(EduGroupGrade.class));
        verify(submissionMapper, never()).update(isNull(), any(UpdateWrapper.class));
    }

    @Test
    @DisplayName("组内已提交成员同分，未提交成员不写入快照也不得分")
    void saveOnlyScoresSubmittedMembers() {
        when(assignmentService.get(ASSIGNMENT)).thenReturn(assignment());
        EduGroup group = new EduGroup();
        group.setId(GROUP);
        group.setCourseId(COURSE);
        group.setStatus(1);
        group.setName("A组");
        when(groupMapper.selectById(GROUP)).thenReturn(group);
        when(gradeMapper.selectOne(any())).thenReturn(null);
        when(gradeMapper.selectMemberRows(ASSIGNMENT, COURSE)).thenReturn(List.of(
                member(3L, null, "GROUP"),
                member(4L, 101L, null)));
        when(gradeMapper.selectGradeRows(ASSIGNMENT, COURSE)).thenReturn(List.of(
                new GroupGradeRow(GROUP, "A组", 2, 1, 88, "不错", LocalDateTime.now())));

        GroupGradeDTO dto = service.save(ASSIGNMENT, GROUP, 88, "不错", 2L);

        ArgumentCaptor<EduGroupGrade> gradeCaptor = ArgumentCaptor.forClass(EduGroupGrade.class);
        verify(gradeMapper).insert(gradeCaptor.capture());
        assertThat(gradeCaptor.getValue().getScore()).isEqualTo(88);

        ArgumentCaptor<EduGroupGradeMember> memberCaptor =
                ArgumentCaptor.forClass(EduGroupGradeMember.class);
        verify(gradeMemberMapper, times(1)).insert(memberCaptor.capture());
        assertThat(memberCaptor.getValue().getUserId()).isEqualTo(4L);
        assertThat(memberCaptor.getValue().getSubmissionId()).isEqualTo(101L);

        verify(submissionMapper, times(1)).update(isNull(), any(UpdateWrapper.class));
        assertThat(dto.groupId()).isEqualTo(GROUP);
        assertThat(dto.score()).isEqualTo(88);
        assertThat(dto.submittedCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("个人已单独评分的成员不被小组分覆盖")
    void saveKeepsIndividualScore() {
        when(assignmentService.get(ASSIGNMENT)).thenReturn(assignment());
        EduGroup group = new EduGroup();
        group.setId(GROUP);
        group.setCourseId(COURSE);
        group.setStatus(1);
        group.setName("A组");
        when(groupMapper.selectById(GROUP)).thenReturn(group);
        when(gradeMapper.selectOne(any())).thenReturn(null);
        when(gradeMapper.selectMemberRows(ASSIGNMENT, COURSE)).thenReturn(List.of(
                member(3L, 13L, "INDIVIDUAL"),
                member(4L, 14L, null)));        when(gradeMapper.selectGradeRows(ASSIGNMENT, COURSE)).thenReturn(List.of(
                new GroupGradeRow(GROUP, "A组", 2, 2, 70, null, LocalDateTime.now())));

        service.save(ASSIGNMENT, GROUP, 70, null, 2L);

        verify(submissionMapper, times(1)).update(isNull(), any(UpdateWrapper.class));
        verify(gradeMemberMapper, times(2)).insert(any(EduGroupGradeMember.class));
    }

    @Test
    @DisplayName("已归档小组不能评分")
    void saveRejectsArchivedGroup() {
        when(assignmentService.get(ASSIGNMENT)).thenReturn(assignment());
        EduGroup group = new EduGroup();
        group.setId(GROUP);
        group.setCourseId(COURSE);
        group.setStatus(0);
        when(groupMapper.selectById(GROUP)).thenReturn(group);

        assertThatThrownBy(() -> service.save(ASSIGNMENT, GROUP, 60, null, 2L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("已归档");
    }

    @Test
    @DisplayName("评分视图按小组聚合成员，含分数来源")
    void listAssemblesMembers() {
        when(assignmentService.get(ASSIGNMENT)).thenReturn(assignment());
        when(gradeMapper.selectGradeRows(ASSIGNMENT, COURSE)).thenReturn(List.of(
                new GroupGradeRow(GROUP, "A组", 2, 1, 92, "优秀", LocalDateTime.now()),
                new GroupGradeRow(6L, "B组", 1, 0, null, null, null)));
        when(gradeMapper.selectMemberRows(ASSIGNMENT, COURSE)).thenReturn(List.of(
                new GroupGradeMemberRow(GROUP, 3L, "student01", null, 12L, 1, 92, "GROUP",
                        LocalDateTime.now()),
                new GroupGradeMemberRow(GROUP, 4L, "student02", null, null, null, null, null, null)));

        List<GroupGradeDTO> rows = service.list(ASSIGNMENT);

        assertThat(rows).hasSize(2);
        assertThat(rows.get(0).members()).hasSize(2);
        assertThat(rows.get(0).members().get(0).scoreSource()).isEqualTo("GROUP");
        assertThat(rows.get(0).submittedCount()).isEqualTo(1);
        assertThat(rows.get(1).members()).isEmpty();
    }

    private static EduAssignment assignment() {
        EduAssignment assignment = new EduAssignment();
        assignment.setId(ASSIGNMENT);
        assignment.setCourseId(COURSE);
        return assignment;
    }

    private static GroupGradeMemberRow member(Long userId, Long submissionId, String scoreSource) {
        return new GroupGradeMemberRow(GROUP, userId, "student0" + userId, null, submissionId, 1,
                submissionId == null ? null : 88, scoreSource, LocalDateTime.now());
    }
}
