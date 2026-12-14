package io.github.kevin.codify.workspace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.entity.EduAssignmentTarget;
import io.github.kevin.codify.mapper.EduAssignmentTargetMapper;
import io.github.kevin.codify.mapper.EduClassMapper;
import io.github.kevin.codify.mapper.EduEnrollmentMapper;
import io.github.kevin.codify.mapper.EduGroupMapper;
import io.github.kevin.codify.mapper.projection.AssignmentTargetProjection.StudentScopeRow;
import io.github.kevin.codify.mapper.projection.AssignmentTargetProjection.TargetRow;
import io.github.kevin.codify.web.dto.req.AssignmentTargetRequest;
import io.github.kevin.codify.web.dto.resp.AssignmentTargetDTO;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

@DisplayName("作业发布范围：写入校验与可见性判定")
class AssignmentTargetServiceTest {

    private static final Long COURSE = 1L;
    private static final Long ASSIGNMENT = 8L;

    private final EduAssignmentTargetMapper targetMapper = mock(EduAssignmentTargetMapper.class);
    private final EduClassMapper classMapper = mock(EduClassMapper.class);
    private final EduGroupMapper groupMapper = mock(EduGroupMapper.class);
    private final EduEnrollmentMapper enrollmentMapper = mock(EduEnrollmentMapper.class);
    private final AssignmentTargetService service = new AssignmentTargetService(
            targetMapper, classMapper, groupMapper, enrollmentMapper);

    @Test
    @DisplayName("班级不属于该课程时拒绝写入且不改动原范围")
    void replaceRejectsForeignClass() {
        when(classMapper.selectCount(any())).thenReturn(0L);
        AssignmentTargetRequest request = request(List.of(99L), null, null);

        assertThatThrownBy(() -> service.replaceTargets(ASSIGNMENT, COURSE, request))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("班级不属于该课程");
        verify(targetMapper, never()).delete(any());
        verify(targetMapper, never()).insert(any(EduAssignmentTarget.class));
    }

    @Test
    @DisplayName("小组不属于该课程时拒绝写入")
    void replaceRejectsForeignGroup() {
        when(groupMapper.selectCount(any())).thenReturn(0L);
        AssignmentTargetRequest request = request(null, List.of(5L), null);

        assertThatThrownBy(() -> service.replaceTargets(ASSIGNMENT, COURSE, request))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("小组不属于该课程");
        verify(targetMapper, never()).delete(any(QueryWrapper.class));
        verify(targetMapper, never()).insert(any(EduAssignmentTarget.class));
    }

    @Test
    @DisplayName("学生未选修该课程时拒绝写入")
    void replaceRejectsNotEnrolledStudent() {
        when(enrollmentMapper.selectEnrolledUserIds(any(), any())).thenReturn(List.of(3L));
        AssignmentTargetRequest request = request(null, null, List.of(3L, 4L));

        assertThatThrownBy(() -> service.replaceTargets(ASSIGNMENT, COURSE, request))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("未选修该课程");
        verify(targetMapper, never()).delete(any());
    }

    @Test
    @DisplayName("三类目标全空即清空范围，回到全课程可见")
    void replaceWithEmptyClearsTargets() {
        service.replaceTargets(ASSIGNMENT, COURSE, request(null, null, null));

        verify(targetMapper).delete(any(QueryWrapper.class));
        verify(targetMapper, never()).insert(any(EduAssignmentTarget.class));
    }

    @Test
    @DisplayName("重复目标去重后落库，班级/小组/学生各一条")
    void replaceDeduplicatesAndPersists() {
        when(classMapper.selectCount(any())).thenReturn(1L);
        when(groupMapper.selectCount(any())).thenReturn(1L);
        when(enrollmentMapper.selectEnrolledUserIds(any(), any())).thenReturn(List.of(3L));
        when(targetMapper.selectTargets(ASSIGNMENT)).thenReturn(List.of(
                row("CLASS", 2L, "班级A"), row("GROUP", 4L, "第 1 组"), row("STUDENT", 3L, "李同学")));

        List<AssignmentTargetDTO> saved = service.replaceTargets(ASSIGNMENT, COURSE,
                request(List.of(2L, 2L), List.of(4L), List.of(3L)));

        ArgumentCaptor<EduAssignmentTarget> captor =
                ArgumentCaptor.forClass(EduAssignmentTarget.class);
        verify(targetMapper, times(3)).insert(captor.capture());
        assertThat(captor.getAllValues()).extracting(EduAssignmentTarget::getTargetType)
                .containsExactly("CLASS", "GROUP", "STUDENT");
        assertThat(saved).extracting(AssignmentTargetDTO::targetName)
                .containsExactly("班级A", "第 1 组", "李同学");
    }

    @Test
    @DisplayName("无范围记录视为全课程可见，存量作业不受影响")
    void courseWideWhenNoTargets() {
        AssignmentTargetService.CourseScopeIndex index =
                new AssignmentTargetService.CourseScopeIndex(Map.of());

        assertThat(index.isVisible(ASSIGNMENT, scope(1L, 4L, "第 1 组"))).isTrue();
        assertThat(index.label(ASSIGNMENT)).isEqualTo("全部课程");
        assertThat(index.hasGroupTarget(ASSIGNMENT)).isFalse();
    }

    @Test
    @DisplayName("范围命中班级、小组、学生任一即可见，未命中则不可见")
    void visibilityMatchesAnyTargetType() {
        AssignmentTargetService.CourseScopeIndex index = index(
                new AssignmentTargetDTO("CLASS", 2L, "班级A"),
                new AssignmentTargetDTO("GROUP", 4L, "第 1 组"),
                new AssignmentTargetDTO("STUDENT", 3L, "李同学"));

        // 命中班级
        assertThat(index.isVisible(ASSIGNMENT, new AssignmentTargetService.StudentScope(
                9L, 2L, null, null))).isTrue();
        // 命中小组
        assertThat(index.isVisible(ASSIGNMENT, scope(9L, 4L, "第 1 组"))).isTrue();
        // 命中学生
        assertThat(index.isVisible(ASSIGNMENT, new AssignmentTargetService.StudentScope(
                3L, 1L, null, null))).isTrue();
        // 三者都不命中
        assertThat(index.isVisible(ASSIGNMENT, new AssignmentTargetService.StudentScope(
                10L, 1L, 6L, "第 2 组"))).isFalse();
        // 无班级无小组的散学生同样不可见
        assertThat(index.isVisible(ASSIGNMENT,
                AssignmentTargetService.StudentScope.ungrouped(10L))).isFalse();
    }

    @Test
    @DisplayName("命中小组范围时返回小组名，否则为空")
    void matchedGroupNameOnlyWhenGroupTargeted() {
        AssignmentTargetService.CourseScopeIndex index = index(
                new AssignmentTargetDTO("GROUP", 4L, "第 1 组"));

        assertThat(index.matchedGroupName(ASSIGNMENT, scope(3L, 4L, "第 1 组"))).isEqualTo("第 1 组");
        assertThat(index.matchedGroupName(ASSIGNMENT, scope(3L, 6L, "第 2 组"))).isNull();
        assertThat(index.hasGroupTarget(ASSIGNMENT)).isTrue();
    }

    @Test
    @DisplayName("范围摘要按班级/小组/学生分别计数")
    void labelCountsEachType() {
        AssignmentTargetService.CourseScopeIndex index = index(
                new AssignmentTargetDTO("CLASS", 1L, "班级A"),
                new AssignmentTargetDTO("CLASS", 2L, "班级B"),
                new AssignmentTargetDTO("GROUP", 4L, "第 1 组"),
                new AssignmentTargetDTO("STUDENT", 3L, "李同学"));

        assertThat(index.label(ASSIGNMENT)).isEqualTo("2 个班级、1 个小组、1 名学生");
    }

    @Test
    @DisplayName("提交时不在范围内直接拒绝")
    void assertSubmissionAllowedRejectsOutOfScope() {
        AssignmentTargetService.CourseScopeIndex index = index(
                new AssignmentTargetDTO("GROUP", 4L, "第 1 组"));

        assertThatThrownBy(() -> service.assertSubmissionAllowed(
                ASSIGNMENT, index, scope(3L, 6L, "第 2 组")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("不在发布范围内");
        // 范围内不抛异常
        service.assertSubmissionAllowed(ASSIGNMENT, index, scope(3L, 4L, "第 1 组"));
    }

    @Test
    @DisplayName("学生归属读取：未选课时返回空归属，不臆造班级或小组")
    void studentScopeEmptyWhenNoEnrollmentRow() {
        when(targetMapper.selectStudentScope(COURSE, 7L)).thenReturn(null);

        AssignmentTargetService.StudentScope scope = service.studentScope(COURSE, 7L);

        assertThat(scope.userId()).isEqualTo(7L);
        assertThat(scope.classId()).isNull();
        assertThat(scope.groupId()).isNull();
    }

    @Test
    @DisplayName("学生归属读取：返回选课班级与小组名")
    void studentScopeMapsRow() {
        StudentScopeRow row = new StudentScopeRow();
        row.setUserId(3L);
        row.setClassId(1L);
        row.setGroupId(4L);
        row.setGroupName("第 1 组");
        when(targetMapper.selectStudentScope(COURSE, 3L)).thenReturn(row);

        AssignmentTargetService.StudentScope scope = service.studentScope(COURSE, 3L);

        assertThat(scope.classId()).isEqualTo(1L);
        assertThat(scope.groupId()).isEqualTo(4L);
        assertThat(scope.groupName()).isEqualTo("第 1 组");
    }

    private static AssignmentTargetRequest request(List<Long> classIds, List<Long> groupIds,
                                                  List<Long> studentIds) {
        AssignmentTargetRequest request = new AssignmentTargetRequest();
        request.setClassIds(classIds);
        request.setGroupIds(groupIds);
        request.setStudentIds(studentIds);
        return request;
    }

    private static AssignmentTargetService.CourseScopeIndex index(AssignmentTargetDTO... targets) {
        return new AssignmentTargetService.CourseScopeIndex(
                Map.of(ASSIGNMENT, List.of(targets)));
    }

    private static AssignmentTargetService.StudentScope scope(Long userId, Long groupId,
                                                             String groupName) {
        return new AssignmentTargetService.StudentScope(userId, null, groupId, groupName);
    }

    private static TargetRow row(String type, Long id, String name) {
        TargetRow row = new TargetRow();
        row.setAssignmentId(ASSIGNMENT);
        row.setTargetType(type);
        row.setTargetId(id);
        row.setTargetName(name);
        return row;
    }
}
