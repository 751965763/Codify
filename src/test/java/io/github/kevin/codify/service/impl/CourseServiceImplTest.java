package io.github.kevin.codify.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.stp.StpUtil;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.entity.EduClass;
import io.github.kevin.codify.entity.EduEnrollment;
import io.github.kevin.codify.mapper.CourseOrgMapper;
import io.github.kevin.codify.mapper.EduAssignmentMapper;
import io.github.kevin.codify.mapper.EduAssignmentTargetMapper;
import io.github.kevin.codify.mapper.EduGroupMapper;
import io.github.kevin.codify.mapper.WorkspaceMapper;
import io.github.kevin.codify.mapper.EduClassMapper;
import io.github.kevin.codify.mapper.EduCourseMapper;
import io.github.kevin.codify.mapper.EduEnrollmentMapper;
import io.github.kevin.codify.mapper.EduTeacherCourseMapper;
import io.github.kevin.codify.mapper.projection.CourseProjection.ClassRow;
import io.github.kevin.codify.mapper.projection.CourseProjection.CourseRow;
import io.github.kevin.codify.mapper.projection.CourseProjection.EnrollmentRow;
import io.github.kevin.codify.mapper.projection.CourseProjection.ImportUserRow;
import io.github.kevin.codify.mapper.projection.CourseProjection.OrgRow;
import io.github.kevin.codify.web.dto.req.ClassUpdateRequest;
import io.github.kevin.codify.web.dto.req.CourseOrgsRequest;
import io.github.kevin.codify.web.dto.req.EnrollImportRequest;
import io.github.kevin.codify.web.dto.resp.CourseDTO;
import io.github.kevin.codify.web.dto.resp.EnrollmentDTO;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

@DisplayName("课程查询批量聚合与权限边界")
class CourseServiceImplTest {

    private final EduCourseMapper courseMapper = mock(EduCourseMapper.class);
    private final EduClassMapper classMapper = mock(EduClassMapper.class);
    private final EduEnrollmentMapper enrollmentMapper = mock(EduEnrollmentMapper.class);
    private final EduTeacherCourseMapper teacherCourseMapper = mock(EduTeacherCourseMapper.class);
    private final CourseOrgMapper courseOrgMapper = mock(CourseOrgMapper.class);
    private final EduAssignmentMapper assignmentMapper = mock(EduAssignmentMapper.class);
    private final WorkspaceMapper workspaceMapper = mock(WorkspaceMapper.class);
    private final EduGroupMapper groupMapper = mock(EduGroupMapper.class);
    private final EduAssignmentTargetMapper assignmentTargetMapper = mock(EduAssignmentTargetMapper.class);
    private final CourseServiceImpl service = new CourseServiceImpl(
            courseMapper, classMapper, enrollmentMapper, teacherCourseMapper, courseOrgMapper,
            assignmentMapper, workspaceMapper, groupMapper, assignmentTargetMapper);

    @Test
    @DisplayName("可见课程一次查询返回 SQL 排序、聚合计数和角色并集标记")
    void visibleCoursesUseOneOrderedProjection() {
        CourseRow teaching = courseRow(2L, true, false, 12L, 3L);
        CourseRow learning = courseRow(8L, false, true, 5L, 1L);
        learning.setIdeMode(null);
        when(courseMapper.selectVisibleCourses(7L, false)).thenReturn(List.of(teaching, learning));

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(7L);
            stp.when(() -> StpUtil.hasRole("super-admin")).thenReturn(false);
            stp.when(() -> StpUtil.hasRole("teacher")).thenReturn(true);
            stp.when(() -> StpUtil.hasRole("student")).thenReturn(true);

            List<CourseDTO> result = service.listVisibleCourses();

            assertThat(result).extracting(CourseDTO::getId).containsExactly(2L, 8L);
            assertThat(result.getFirst().getStudentCount()).isEqualTo(12L);
            assertThat(result.getFirst().getClassCount()).isEqualTo(3L);
            assertThat(result.getFirst().getTeaching()).isTrue();
            assertThat(result.getFirst().getLearning()).isFalse();
            assertThat(result.getLast().getTeaching()).isFalse();
            assertThat(result.getLast().getLearning()).isTrue();
            assertThat(result.getLast().getIdeMode()).isEqualTo("MONACO");
            verify(courseMapper).selectVisibleCourses(7L, false);
            verifyNoInteractions(classMapper, enrollmentMapper, teacherCourseMapper);
        }
    }

    @Test
    @DisplayName("身份解析失败拒绝且不查询持久层")
    void missingIdentityFailsClosed() {
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong)
                    .thenThrow(new NotLoginException("未登录", "login", "token"));

            assertThatThrownBy(service::listVisibleCourses).isInstanceOf(NotLoginException.class);
            verifyNoInteractions(courseMapper, classMapper, enrollmentMapper, teacherCourseMapper);
        }
    }

    @Test
    @DisplayName("班级列表一次聚合人数，不再逐班 count")
    void classListUsesOneSummaryQuery() {
        ClassRow row = new ClassRow();
        row.setId(4L);
        row.setCourseId(9L);
        row.setName("软件 1 班");
        row.setTerm("2026 秋");
        row.setStudentCount(23L);
        row.setCreatedAt(LocalDateTime.of(2026, 9, 1, 8, 0));
        when(classMapper.selectClassSummaries(9L)).thenReturn(List.of(row));

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(1L);
            stp.when(() -> StpUtil.hasRole("super-admin")).thenReturn(true);

            var result = service.listClasses(9L);

            assertThat(result).singleElement().satisfies(dto -> {
                assertThat(dto.getId()).isEqualTo(4L);
                assertThat(dto.getCourseId()).isEqualTo(9L);
                assertThat(dto.getName()).isEqualTo("软件 1 班");
                assertThat(dto.getTerm()).isEqualTo("2026 秋");
                assertThat(dto.getStudentCount()).isEqualTo(23L);
                assertThat(dto.getCreatedAt()).isEqualTo(row.getCreatedAt());
            });
            verify(classMapper).selectClassSummaries(9L);
            verifyNoInteractions(courseMapper, enrollmentMapper, teacherCourseMapper);
        }
    }

    @Test
    @DisplayName("选课列表一次连接用户和班级，保留空关联字段")
    void enrollmentListUsesOneJoinedProjection() {
        EnrollmentRow complete = enrollmentRow(3L, 5L, 8L);
        complete.setUsername("alice");
        complete.setNickname("Alice");
        complete.setClassName("软件 1 班");
        EnrollmentRow orphan = enrollmentRow(6L, null, 99L);
        when(enrollmentMapper.selectEnrollmentRows(9L)).thenReturn(List.of(complete, orphan));

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(1L);
            stp.when(() -> StpUtil.hasRole("super-admin")).thenReturn(true);

            List<EnrollmentDTO> result = service.listEnrollments(9L);

            assertThat(result).extracting(EnrollmentDTO::getId).containsExactly(3L, 6L);
            assertThat(result.getFirst().getUsername()).isEqualTo("alice");
            assertThat(result.getFirst().getNickname()).isEqualTo("Alice");
            assertThat(result.getFirst().getClassName()).isEqualTo("软件 1 班");
            assertThat(result.getLast().getClassId()).isNull();
            assertThat(result.getLast().getUsername()).isNull();
            assertThat(result.getLast().getClassName()).isNull();
            verify(enrollmentMapper).selectEnrollmentRows(9L);
            verifyNoInteractions(courseMapper, classMapper, teacherCourseMapper);
        }
    }

    @Test
    @DisplayName("导入一次批量查用户和查重，保留重复项及未找到反馈顺序")
    void importUsesOneLookupAndPreservesFeedbackSemantics() {
        EnrollImportRequest request = new EnrollImportRequest();
        request.setClassId(8L);
        request.setUsernames(List.of(" alice ", "alice", "missing", "missing", "", "bob", "ALICE"));
        when(enrollmentMapper.selectImportUsers(9L, List.of("alice", "missing", "bob", "ALICE")))
                .thenReturn(List.of(importUser("alice", 5L, false), importUser("missing", null, false),
                        importUser("bob", 6L, true), importUser("ALICE", 5L, false)));
        when(classMapper.selectCount(any())).thenReturn(1L);

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(1L);
            stp.when(() -> StpUtil.hasRole("super-admin")).thenReturn(true);

            var result = service.importEnrollments(9L, request);

            assertThat(result.getImported()).isEqualTo(1);
            assertThat(result.getNotFound()).containsExactly("missing");
            assertThat(result.getSkipped()).containsExactly("alice", "bob", "ALICE");
            ArgumentCaptor<EduEnrollment> inserted = ArgumentCaptor.forClass(EduEnrollment.class);
            verify(enrollmentMapper).insert(inserted.capture());
            assertThat(inserted.getValue().getCourseId()).isEqualTo(9L);
            assertThat(inserted.getValue().getClassId()).isEqualTo(8L);
            assertThat(inserted.getValue().getUserId()).isEqualTo(5L);
            assertThat(inserted.getValue().getEnrolledAt()).isNotNull();
            verify(enrollmentMapper).selectImportUsers(9L,
                    List.of("alice", "missing", "bob", "ALICE"));
            verify(classMapper).selectCount(any());
            verifyNoInteractions(courseMapper, teacherCourseMapper);
        }
    }

    @Test
    @DisplayName("空名单不发起批量查询，无管理权限时查询前拒绝")
    void emptyImportAndPermissionDenialRemainSafe() {
        EnrollImportRequest request = new EnrollImportRequest();
        request.setUsernames(java.util.Arrays.asList(" ", null));
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(7L);
            stp.when(() -> StpUtil.hasRole("super-admin")).thenReturn(true);
            var emptyResult = service.importEnrollments(9L, request);
            assertThat(emptyResult.getImported()).isZero();
            assertThat(emptyResult.getNotFound()).isEmpty();
            assertThat(emptyResult.getSkipped()).isEmpty();
            verifyNoInteractions(enrollmentMapper);
        }

        when(teacherCourseMapper.selectCount(any())).thenReturn(0L);
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(7L);
            stp.when(() -> StpUtil.hasRole("super-admin")).thenReturn(false);
            stp.when(() -> StpUtil.hasRole("teacher")).thenReturn(true);

            assertThatThrownBy(() -> service.listEnrollments(9L))
                    .isInstanceOf(BusinessException.class);
            verifyNoInteractions(courseMapper, classMapper, enrollmentMapper);
        }
    }

    @Test
    @DisplayName("课程访问校验按当前用户与课程关系 fail-close")
    void courseAccessUsesVisibleCourseQuery() {
        when(courseMapper.countVisibleCourse(9L, 7L, false)).thenReturn(0L);
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(7L);
            stp.when(() -> StpUtil.hasRole("super-admin")).thenReturn(false);

            assertThatThrownBy(() -> service.assertCourseAccess(9L))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("无权访问");
            verify(courseMapper).countVisibleCourse(9L, 7L, false);
        }
    }

    @Test
    @DisplayName("导入选课拒绝不属于当前课程的班级")
    void importRejectsClassFromAnotherCourse() {
        EnrollImportRequest request = new EnrollImportRequest();
        request.setClassId(99L);
        request.setUsernames(List.of("alice"));
        when(classMapper.selectCount(any())).thenReturn(0L);

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(1L);
            stp.when(() -> StpUtil.hasRole("super-admin")).thenReturn(true);

            assertThatThrownBy(() -> service.importEnrollments(9L, request))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("班级不属于该课程");
            verifyNoInteractions(enrollmentMapper);
        }
    }

    @Test
    @DisplayName("课程组织通过内部投影转换为 Web DTO")
    void courseOrgsAreMappedInService() {
        OrgRow row = new OrgRow();
        row.setOrgId(3L);
        row.setOrgName("计算机学院");
        row.setOrgCode("CS");
        row.setMemberCount(12L);
        when(courseOrgMapper.selectOrgsByCourse(9L)).thenReturn(List.of(row));

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(1L);
            stp.when(() -> StpUtil.hasRole("super-admin")).thenReturn(true);

            var result = service.listCourseOrgs(9L);

            assertThat(result).singleElement().satisfies(dto -> {
                assertThat(dto.getOrgId()).isEqualTo(3L);
                assertThat(dto.getOrgName()).isEqualTo("计算机学院");
                assertThat(dto.getOrgCode()).isEqualTo("CS");
                assertThat(dto.getMemberCount()).isEqualTo(12L);
            });
        }
    }

    @Test
    @DisplayName("课程删除保留工作区、作业和考试引用，空课程清理组织关系")
    void deleteProtectsBusinessReferencesAndCleansOrgLinks() {
        when(workspaceMapper.selectCount(any())).thenReturn(0L);
        when(assignmentMapper.selectCount(any())).thenReturn(1L);
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(1L);
            stp.when(() -> StpUtil.hasRole("super-admin")).thenReturn(true);
            assertThatThrownBy(() -> service.delete(9L)).isInstanceOf(BusinessException.class)
                    .hasMessageContaining("作业或考试");
            verify(courseMapper, never()).deleteById(anyLong());
            verifyNoInteractions(courseOrgMapper);

            when(assignmentMapper.selectCount(any())).thenReturn(0L);
            service.delete(9L);
            verify(courseOrgMapper).delete(any());
            verify(courseMapper).deleteById(9L);

            when(workspaceMapper.selectCount(any())).thenReturn(2L);
            assertThatThrownBy(() -> service.delete(9L)).hasMessageContaining("工作区");
        }
    }

    @Test
    @DisplayName("修改班级校验归属与重名，并回填聚合人数")
    void updateClassRenamesAndReturnsAggregatedCount() {
        EduClass existing = new EduClass();
        existing.setId(4L);
        existing.setCourseId(9L);
        existing.setName("1");
        existing.setTerm("2026春");
        when(classMapper.selectOne(any())).thenReturn(existing);
        when(classMapper.selectCount(any())).thenReturn(0L);
        ClassRow row = new ClassRow();
        row.setId(4L);
        row.setCourseId(9L);
        row.setName("25软件技术1班");
        row.setTerm("2026春");
        row.setStudentCount(49L);
        when(classMapper.selectClassSummaries(9L)).thenReturn(List.of(row));

        ClassUpdateRequest request = new ClassUpdateRequest();
        request.setName(" 25软件技术1班 ");
        request.setTerm("2026春");

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(1L);
            stp.when(() -> StpUtil.hasRole("super-admin")).thenReturn(true);

            var dto = service.updateClass(9L, 4L, request);

            assertThat(dto.getName()).isEqualTo("25软件技术1班");
            assertThat(dto.getStudentCount()).isEqualTo(49L);
            ArgumentCaptor<EduClass> updated = ArgumentCaptor.forClass(EduClass.class);
            verify(classMapper).updateById(updated.capture());
            assertThat(updated.getValue().getName()).isEqualTo("25软件技术1班");
        }
    }

    @Test
    @DisplayName("修改不存在的班级直接拒绝，不写库")
    void updateClassRejectsForeignClass() {
        when(classMapper.selectOne(any())).thenReturn(null);

        ClassUpdateRequest request = new ClassUpdateRequest();
        request.setName("改名");

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(1L);
            stp.when(() -> StpUtil.hasRole("super-admin")).thenReturn(true);

            assertThatThrownBy(() -> service.updateClass(9L, 99L, request))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("班级不存在");
            verify(classMapper, never()).updateById(any(EduClass.class));
        }
    }

    @Test
    @DisplayName("删除班级解除学生与小组归属但保留选课，被作业范围引用时拒绝")
    void deleteClassKeepsEnrollmentsAndGuardsAssignmentTargets() {
        EduClass existing = new EduClass();
        existing.setId(4L);
        existing.setCourseId(9L);
        existing.setName("1");
        when(classMapper.selectOne(any())).thenReturn(existing);
        when(assignmentTargetMapper.selectCount(any())).thenReturn(1L);

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(1L);
            stp.when(() -> StpUtil.hasRole("super-admin")).thenReturn(true);

            assertThatThrownBy(() -> service.deleteClass(9L, 4L))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("发布范围");
            verify(classMapper, never()).deleteById(anyLong());
            verifyNoInteractions(enrollmentMapper, groupMapper);

            when(assignmentTargetMapper.selectCount(any())).thenReturn(0L);
            service.deleteClass(9L, 4L);

            verify(enrollmentMapper).update(any(), any());
            verify(groupMapper).update(any(), any());
            verify(classMapper).deleteById(4L);
        }
    }

    @Test
    @DisplayName("组织关联指定班级时回填未编班学生，班级不属于课程则拒绝")
    void setCourseOrgsAssignsUnassignedStudentsToClass() {
        CourseOrgsRequest request = new CourseOrgsRequest();
        request.setOrgIds(List.of(3L));
        request.setClassId(8L);
        when(classMapper.selectCount(any())).thenReturn(1L);
        when(courseOrgMapper.selectOrgIdsByCourse(9L)).thenReturn(List.of(3L));
        when(enrollmentMapper.selectUserIdsByOrgs(List.of(3L))).thenReturn(List.of(5L, 6L));
        when(enrollmentMapper.insertIgnoreEnrollments(9L, 8L, List.of(5L, 6L))).thenReturn(2);
        when(enrollmentMapper.assignUnassignedToClass(9L, 8L)).thenReturn(49);

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(1L);
            stp.when(() -> StpUtil.hasRole("super-admin")).thenReturn(true);

            int added = service.setCourseOrgs(9L, request);

            assertThat(added).isEqualTo(2);
            verify(enrollmentMapper).insertIgnoreEnrollments(9L, 8L, List.of(5L, 6L));
            verify(enrollmentMapper).assignUnassignedToClass(9L, 8L);
        }

        when(classMapper.selectCount(any())).thenReturn(0L);
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(1L);
            stp.when(() -> StpUtil.hasRole("super-admin")).thenReturn(true);

            assertThatThrownBy(() -> service.setCourseOrgs(9L, request))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("班级不属于该课程");
            // 校验失败时不得再触发第二次编班回填
            verify(enrollmentMapper, times(1)).assignUnassignedToClass(anyLong(), anyLong());
        }
    }

    private CourseRow courseRow(Long id, boolean teaching, boolean learning,
                                long studentCount, long classCount) {
        CourseRow row = new CourseRow();
        row.setId(id);
        row.setCode("C" + id);
        row.setName("课程" + id);
        row.setIdeMode("CODE_SERVER");
        row.setStudentCount(studentCount);
        row.setClassCount(classCount);
        row.setTeaching(teaching);
        row.setLearning(learning);
        return row;
    }

    private EnrollmentRow enrollmentRow(Long id, Long classId, Long userId) {
        EnrollmentRow row = new EnrollmentRow();
        row.setId(id);
        row.setClassId(classId);
        row.setUserId(userId);
        row.setEnrolledAt(LocalDateTime.of(2026, 9, 1, 8, 0));
        return row;
    }

    private ImportUserRow importUser(String requestedUsername, Long id, boolean alreadyEnrolled) {
        ImportUserRow row = new ImportUserRow();
        row.setRequestedUsername(requestedUsername);
        row.setId(id);
        row.setUsername(id == null ? null : requestedUsername);
        row.setAlreadyEnrolled(alreadyEnrolled);
        return row;
    }
}
