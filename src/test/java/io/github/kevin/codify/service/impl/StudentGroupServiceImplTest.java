package io.github.kevin.codify.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.entity.EduGroup;
import io.github.kevin.codify.entity.EduGroupMember;
import io.github.kevin.codify.mapper.EduClassMapper;
import io.github.kevin.codify.mapper.EduEnrollmentMapper;
import io.github.kevin.codify.mapper.EduGroupMapper;
import io.github.kevin.codify.mapper.EduGroupMemberMapper;
import io.github.kevin.codify.mapper.projection.StudentGroupProjection.GroupRow;
import io.github.kevin.codify.mapper.projection.StudentGroupProjection.MemberRow;
import io.github.kevin.codify.mapper.projection.StudentGroupProjection.UngroupedStudentRow;
import io.github.kevin.codify.service.CourseService;
import io.github.kevin.codify.web.dto.req.GroupCreateRequest;
import io.github.kevin.codify.web.dto.req.GroupMemberAddRequest;
import io.github.kevin.codify.web.dto.req.GroupUpdateRequest;
import io.github.kevin.codify.web.dto.resp.GroupDTO;
import io.github.kevin.codify.web.dto.resp.GroupMemberAddResult;
import io.github.kevin.codify.web.dto.resp.GroupMemberDTO;
import io.github.kevin.codify.web.dto.resp.UngroupedStudentDTO;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

@DisplayName("学生分组：一人一组约束与成员校验")
class StudentGroupServiceImplTest {

    private final EduGroupMapper groupMapper = mock(EduGroupMapper.class);
    private final EduGroupMemberMapper memberMapper = mock(EduGroupMemberMapper.class);
    private final EduClassMapper classMapper = mock(EduClassMapper.class);
    private final EduEnrollmentMapper enrollmentMapper = mock(EduEnrollmentMapper.class);
    private final CourseService courseService = mock(CourseService.class);
    private final StudentGroupServiceImpl service = new StudentGroupServiceImpl(
            groupMapper, memberMapper, classMapper, enrollmentMapper, courseService);

    @Test
    @DisplayName("同名启用小组拒绝重复创建")
    void createRejectsDuplicateActiveName() {
        when(groupMapper.selectCount(any())).thenReturn(1L);
        GroupCreateRequest request = createRequest("第 1 组");

        assertThatThrownBy(() -> service.createGroup(9L, request))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("已存在同名小组");
        verify(groupMapper, never()).insert(any(EduGroup.class));
    }

    @Test
    @DisplayName("新建小组写入启用状态与创建人")
    void createPersistsActiveGroupWithCreator() {
        when(groupMapper.selectCount(any())).thenReturn(0L);
        GroupCreateRequest request = createRequest(" 第 2 组 ");

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(7L);

            GroupDTO dto = service.createGroup(9L, request);

            assertThat(dto.getCourseId()).isEqualTo(9L);
            assertThat(dto.getName()).isEqualTo("第 2 组");
            assertThat(dto.getMemberCount()).isZero();
            ArgumentCaptor<EduGroup> captor = ArgumentCaptor.forClass(EduGroup.class);
            verify(groupMapper).insert(captor.capture());
            assertThat(captor.getValue().getStatus()).isEqualTo(EduGroup.STATUS_ACTIVE);
            assertThat(captor.getValue().getCreatedBy()).isEqualTo(7L);
        }
    }

    @Test
    @DisplayName("批量添加：未选课与已分组的成员分别跳过，其余写入")
    void addMembersSkipsNotEnrolledAndAlreadyGrouped() {
        when(groupMapper.selectById(11L)).thenReturn(group(11L, 9L, EduGroup.STATUS_ACTIVE));
        when(enrollmentMapper.selectEnrolledUserIds(9L, List.of(1L, 2L, 3L, 4L)))
                .thenReturn(List.of(1L, 2L, 3L));
        when(memberMapper.selectGroupedUserIds(9L, List.of(1L, 2L, 3L)))
                .thenReturn(List.of(3L));
        when(memberMapper.insert(any(EduGroupMember.class))).thenReturn(1);

        GroupMemberAddResult result = service.addMembers(11L, memberRequest(1L, 2L, 3L, 4L));

        assertThat(result.getAdded()).isEqualTo(2);
        assertThat(result.getAlreadyGrouped()).containsExactly(3L);
        assertThat(result.getNotEnrolled()).containsExactly(4L);
        ArgumentCaptor<EduGroupMember> captor = ArgumentCaptor.forClass(EduGroupMember.class);
        verify(memberMapper, org.mockito.Mockito.times(2)).insert(captor.capture());
        assertThat(captor.getAllValues()).extracting(EduGroupMember::getUserId)
                .containsExactly(1L, 2L);
        assertThat(captor.getAllValues()).allSatisfy(member -> {
            assertThat(member.getCourseId()).isEqualTo(9L);
            assertThat(member.getMemberRole()).isEqualTo(EduGroupMember.ROLE_MEMBER);
        });
    }

    @Test
    @DisplayName("已归档小组拒绝添加成员")
    void addMembersRejectsArchivedGroup() {
        when(groupMapper.selectById(11L)).thenReturn(group(11L, 9L, EduGroup.STATUS_ARCHIVED));

        assertThatThrownBy(() -> service.addMembers(11L, memberRequest(1L)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("已归档");
        verify(memberMapper, never()).insert(any(EduGroupMember.class));
    }

    @Test
    @DisplayName("组长必须是本组成员")
    void setLeaderRejectsNonMember() {
        when(groupMapper.selectById(11L)).thenReturn(group(11L, 9L, EduGroup.STATUS_ACTIVE));
        when(memberMapper.selectCount(any())).thenReturn(0L);

        assertThatThrownBy(() -> service.setLeader(11L, 5L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("组长必须是本组成员");
        verify(memberMapper, never()).update(any(EduGroupMember.class), any());
        verify(groupMapper, never()).updateById(any(EduGroup.class));
    }

    @Test
    @DisplayName("更新小组后响应按列表口径回填成员数与组长姓名")
    void updateBackfillsMemberCountAndLeaderName() {
        EduGroup existing = group(11L, 9L, EduGroup.STATUS_ACTIVE);
        existing.setLeaderUserId(5L);
        when(groupMapper.selectById(11L)).thenReturn(existing);
        GroupRow row = new GroupRow();
        row.setId(11L);
        row.setCourseId(9L);
        row.setName("第 1 组-改");
        row.setLeaderUserId(5L);
        row.setLeaderName("张同学");
        row.setMemberCount(2L);
        row.setStatus(EduGroup.STATUS_ACTIVE);
        when(groupMapper.selectGroupSummary(11L)).thenReturn(row);
        GroupUpdateRequest request = new GroupUpdateRequest();
        request.setName("第 1 组-改");

        GroupDTO dto = service.updateGroup(11L, request);

        assertThat(dto.getMemberCount()).isEqualTo(2L);
        assertThat(dto.getLeaderName()).isEqualTo("张同学");
        assertThat(dto.getName()).isEqualTo("第 1 组-改");
    }

    @Test
    @DisplayName("设置组长时先把全组降为组员再提升目标成员")
    void setLeaderDowngradesThenPromotes() {
        when(groupMapper.selectById(11L)).thenReturn(group(11L, 9L, EduGroup.STATUS_ACTIVE));
        when(memberMapper.selectCount(any())).thenReturn(1L);

        service.setLeader(11L, 5L);

        ArgumentCaptor<EduGroupMember> captor = ArgumentCaptor.forClass(EduGroupMember.class);
        verify(memberMapper, org.mockito.Mockito.times(2)).update(captor.capture(), any());
        assertThat(captor.getAllValues()).extracting(EduGroupMember::getMemberRole)
                .containsExactly(EduGroupMember.ROLE_MEMBER, EduGroupMember.ROLE_LEADER);
        ArgumentCaptor<EduGroup> groupCaptor = ArgumentCaptor.forClass(EduGroup.class);
        verify(groupMapper).updateById(groupCaptor.capture());
        assertThat(groupCaptor.getValue().getLeaderUserId()).isEqualTo(5L);
    }

    @Test
    @DisplayName("移除组长时用 UpdateWrapper 显式置空组长字段")
    @SuppressWarnings("unchecked")
    void removeLeaderClearsGroupLeader() {
        EduGroup existing = group(11L, 9L, EduGroup.STATUS_ACTIVE);
        existing.setLeaderUserId(5L);
        when(groupMapper.selectById(11L)).thenReturn(existing);
        when(memberMapper.delete(any())).thenReturn(1);

        service.removeMember(11L, 5L);

        // updateById 会按 NOT_NULL 策略跳过 null 字段，必须走 UpdateWrapper 才真正置空
        ArgumentCaptor<UpdateWrapper<EduGroup>> captor = ArgumentCaptor.forClass(UpdateWrapper.class);
        verify(groupMapper).update(isNull(), captor.capture());
        UpdateWrapper<EduGroup> wrapper = captor.getValue();
        assertThat(wrapper.getSqlSet()).contains("leader_user_id");
        assertThat(wrapper.getParamNameValuePairs().values()).containsExactly((Object) null);
        verify(groupMapper, never()).updateById(any(EduGroup.class));
    }

    @Test
    @DisplayName("移除非组长成员时不改动小组组长字段")
    @SuppressWarnings("unchecked")
    void removePlainMemberKeepsLeader() {
        EduGroup existing = group(11L, 9L, EduGroup.STATUS_ACTIVE);
        existing.setLeaderUserId(5L);
        when(groupMapper.selectById(11L)).thenReturn(existing);
        when(memberMapper.delete(any())).thenReturn(1);

        service.removeMember(11L, 6L);

        verify(groupMapper, never()).update(any(), any(UpdateWrapper.class));
        verify(groupMapper, never()).updateById(any(EduGroup.class));
    }

    @Test
    @DisplayName("已被作业发布或评分引用的小组禁止物理删除")
    void deleteRejectsReferencedGroup() {
        when(groupMapper.selectById(11L)).thenReturn(group(11L, 9L, EduGroup.STATUS_ACTIVE));
        when(groupMapper.countAssignmentTargets(11L)).thenReturn(1L);
        when(groupMapper.countGroupGrades(11L)).thenReturn(0L);

        assertThatThrownBy(() -> service.deleteGroup(11L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("改为归档");
        verify(groupMapper, never()).deleteById(anyLong());
    }

    @Test
    @DisplayName("无引用的小组连同成员一并删除")
    void deleteRemovesMembersAndGroup() {
        when(groupMapper.selectById(11L)).thenReturn(group(11L, 9L, EduGroup.STATUS_ACTIVE));
        when(groupMapper.countAssignmentTargets(11L)).thenReturn(0L);
        when(groupMapper.countGroupGrades(11L)).thenReturn(0L);

        service.deleteGroup(11L);

        verify(memberMapper).delete(any());
        verify(groupMapper).deleteById(11L);
    }

    @Test
    @DisplayName("成员明细与未分组学生按 SQL 投影转换")
    void memberAndUngroupedQueriesMapProjections() {
        when(groupMapper.selectById(11L)).thenReturn(group(11L, 9L, EduGroup.STATUS_ACTIVE));
        MemberRow member = new MemberRow();
        member.setUserId(5L);
        member.setUsername("student01");
        member.setNickname("张同学");
        member.setMemberRole(EduGroupMember.ROLE_LEADER);
        member.setClassName("软件 1 班");
        when(memberMapper.selectMemberRows(11L)).thenReturn(List.of(member));

        List<GroupMemberDTO> members = service.listMembers(11L);

        assertThat(members).singleElement().satisfies(dto -> {
            assertThat(dto.getUserId()).isEqualTo(5L);
            assertThat(dto.getMemberRole()).isEqualTo(EduGroupMember.ROLE_LEADER);
            assertThat(dto.getClassName()).isEqualTo("软件 1 班");
        });

        UngroupedStudentRow row = new UngroupedStudentRow();
        row.setUserId(6L);
        row.setUsername("student02");
        row.setNickname("李同学");
        when(memberMapper.selectUngroupedStudents(9L)).thenReturn(List.of(row));

        List<UngroupedStudentDTO> ungrouped = service.listUngroupedStudents(9L);

        assertThat(ungrouped).singleElement().satisfies(dto -> {
            assertThat(dto.getUserId()).isEqualTo(6L);
            assertThat(dto.getUsername()).isEqualTo("student02");
        });
    }

    private static GroupCreateRequest createRequest(String name) {
        GroupCreateRequest request = new GroupCreateRequest();
        request.setName(name);
        return request;
    }

    private static GroupMemberAddRequest memberRequest(Long... userIds) {
        GroupMemberAddRequest request = new GroupMemberAddRequest();
        request.setUserIds(List.of(userIds));
        return request;
    }

    private static EduGroup group(Long id, Long courseId, int status) {
        EduGroup group = new EduGroup();
        group.setId(id);
        group.setCourseId(courseId);
        group.setName("第 1 组");
        group.setStatus(status);
        return group;
    }
}
