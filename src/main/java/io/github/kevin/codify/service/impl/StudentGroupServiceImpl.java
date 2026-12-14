package io.github.kevin.codify.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import io.github.kevin.codify.common.ApiCode;
import io.github.kevin.codify.common.BusinessException;
import io.github.kevin.codify.entity.EduClass;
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
import io.github.kevin.codify.service.StudentGroupService;
import io.github.kevin.codify.web.dto.req.GroupCreateRequest;
import io.github.kevin.codify.web.dto.req.GroupMemberAddRequest;
import io.github.kevin.codify.web.dto.req.GroupUpdateRequest;
import io.github.kevin.codify.web.dto.resp.GroupDTO;
import io.github.kevin.codify.web.dto.resp.GroupMemberAddResult;
import io.github.kevin.codify.web.dto.resp.GroupMemberDTO;
import io.github.kevin.codify.web.dto.resp.UngroupedStudentDTO;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 学生分组服务实现（V1.2 G1）。
 *
 * <p>数据范围复用 {@link CourseService}：读接口校验课程可见范围，写接口校验任课教师/超管。
 * 「同一课程内一人一组」由 {@code edu_group_member.uk_edu_group_course_user} 兜底，
 * 服务层先查后插以给出可读的跳过原因。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StudentGroupServiceImpl implements StudentGroupService {

    private static final int NAME_MAX_LENGTH = 64;
    private static final int DESC_MAX_LENGTH = 255;

    private final EduGroupMapper groupMapper;
    private final EduGroupMemberMapper memberMapper;
    private final EduClassMapper classMapper;
    private final EduEnrollmentMapper enrollmentMapper;
    private final CourseService courseService;

    @Override
    @Transactional(readOnly = true)
    public List<GroupDTO> listGroups(Long courseId) {
        courseService.assertCourseAccess(courseId);
        return groupMapper.selectGroupSummaries(courseId).stream().map(this::toDto).toList();
    }

    @Override
    @Transactional
    public GroupDTO createGroup(Long courseId, GroupCreateRequest request) {
        courseService.assertCourseManageable(courseId);
        String name = requireName(request.getName());
        if (request.getClassId() != null) {
            assertClassInCourse(courseId, request.getClassId());
        }
        if (activeNameExists(courseId, name, null)) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "该课程下已存在同名小组：" + name);
        }
        EduGroup group = new EduGroup();
        group.setCourseId(courseId);
        group.setClassId(request.getClassId());
        group.setName(name);
        group.setDescription(trimToNull(request.getDescription(), DESC_MAX_LENGTH, "小组说明"));
        group.setStatus(EduGroup.STATUS_ACTIVE);
        group.setCreatedBy(StpUtil.getLoginIdAsLong());
        groupMapper.insert(group);
        return toDto(group);
    }

    @Override
    @Transactional
    public GroupDTO updateGroup(Long groupId, GroupUpdateRequest request) {
        EduGroup group = requireGroup(groupId);
        courseService.assertCourseManageable(group.getCourseId());
        if (request.getName() != null) {
            String name = requireName(request.getName());
            if (activeNameExists(group.getCourseId(), name, groupId)) {
                throw new BusinessException(ApiCode.VALIDATION_ERROR, "该课程下已存在同名小组：" + name);
            }
            group.setName(name);
        }
        if (request.getClassId() != null) {
            assertClassInCourse(group.getCourseId(), request.getClassId());
            group.setClassId(request.getClassId());
        }
        if (request.getDescription() != null) {
            group.setDescription(trimToNull(request.getDescription(), DESC_MAX_LENGTH, "小组说明"));
        }
        if (request.getStatus() != null) {
            group.setStatus(request.getStatus());
        }
        groupMapper.updateById(group);
        return toDto(group);
    }

    @Override
    @Transactional
    public void deleteGroup(Long groupId) {
        EduGroup group = requireGroup(groupId);
        courseService.assertCourseManageable(group.getCourseId());
        if (nullSafe(groupMapper.countAssignmentTargets(groupId)) > 0
                || nullSafe(groupMapper.countGroupGrades(groupId)) > 0) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR,
                    "该小组已被作业发布或已产生评分记录，请改为归档（status=0）");
        }
        // 外键已声明级联删除；显式删除兼容未建外键的存量库
        memberMapper.delete(new QueryWrapper<EduGroupMember>().eq("group_id", groupId));
        groupMapper.deleteById(groupId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<GroupMemberDTO> listMembers(Long groupId) {
        EduGroup group = requireGroup(groupId);
        courseService.assertCourseAccess(group.getCourseId());
        return memberMapper.selectMemberRows(groupId).stream().map(this::toDto).toList();
    }

    @Override
    @Transactional
    public GroupMemberAddResult addMembers(Long groupId, GroupMemberAddRequest request) {
        EduGroup group = requireGroup(groupId);
        courseService.assertCourseManageable(group.getCourseId());
        if (group.getStatus() != null && group.getStatus() == EduGroup.STATUS_ARCHIVED) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "小组已归档，请先启用后再添加成员");
        }
        LinkedHashSet<Long> unique = new LinkedHashSet<>();
        if (request.getUserIds() != null) {
            for (Long userId : request.getUserIds()) {
                if (userId != null) {
                    unique.add(userId);
                }
            }
        }
        if (unique.isEmpty()) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "请选择要添加的学生");
        }
        List<Long> candidates = List.copyOf(unique);
        Set<Long> enrolled = new HashSet<>(
                enrollmentMapper.selectEnrolledUserIds(group.getCourseId(), candidates));
        List<Long> notEnrolled = candidates.stream().filter(id -> !enrolled.contains(id)).toList();
        List<Long> enrolledCandidates = candidates.stream().filter(enrolled::contains).toList();
        Set<Long> grouped = new HashSet<>(
                memberMapper.selectGroupedUserIds(group.getCourseId(), enrolledCandidates));
        List<Long> alreadyGrouped = enrolledCandidates.stream().filter(grouped::contains).toList();
        List<Long> toAdd = enrolledCandidates.stream().filter(id -> !grouped.contains(id)).toList();

        LocalDateTime now = LocalDateTime.now();
        int added = 0;
        for (Long userId : toAdd) {
            EduGroupMember member = new EduGroupMember();
            member.setGroupId(groupId);
            member.setCourseId(group.getCourseId());
            member.setUserId(userId);
            member.setMemberRole(EduGroupMember.ROLE_MEMBER);
            member.setJoinedAt(now);
            memberMapper.insert(member);
            added++;
        }
        GroupMemberAddResult result = new GroupMemberAddResult();
        result.setAdded(added);
        result.setAlreadyGrouped(List.copyOf(alreadyGrouped));
        result.setNotEnrolled(List.copyOf(notEnrolled));
        return result;
    }

    @Override
    @Transactional
    public void removeMember(Long groupId, Long userId) {
        EduGroup group = requireGroup(groupId);
        courseService.assertCourseManageable(group.getCourseId());
        int removed = memberMapper.delete(new QueryWrapper<EduGroupMember>()
                .eq("group_id", groupId).eq("user_id", userId));
        if (removed == 0) {
            throw new BusinessException(ApiCode.NOT_FOUND, "该学生不在此小组");
        }
        if (userId != null && userId.equals(group.getLeaderUserId())) {
            // updateById 受 FieldStrategy.NOT_NULL 影响会跳过 null 字段，置空必须用 UpdateWrapper 显式 set
            groupMapper.update(null, new UpdateWrapper<EduGroup>()
                    .eq("id", groupId)
                    .set("leader_user_id", null));
        }
    }

    @Override
    @Transactional
    public void setLeader(Long groupId, Long userId) {
        EduGroup group = requireGroup(groupId);
        courseService.assertCourseManageable(group.getCourseId());
        Long membership = memberMapper.selectCount(new QueryWrapper<EduGroupMember>()
                .eq("group_id", groupId).eq("user_id", userId));
        if (membership == null || membership == 0) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "组长必须是本组成员");
        }
        EduGroupMember downgrade = new EduGroupMember();
        downgrade.setMemberRole(EduGroupMember.ROLE_MEMBER);
        memberMapper.update(downgrade,
                new UpdateWrapper<EduGroupMember>().eq("group_id", groupId));
        EduGroupMember upgrade = new EduGroupMember();
        upgrade.setMemberRole(EduGroupMember.ROLE_LEADER);
        memberMapper.update(upgrade, new UpdateWrapper<EduGroupMember>()
                .eq("group_id", groupId).eq("user_id", userId));
        group.setLeaderUserId(userId);
        groupMapper.updateById(group);
    }

    @Override
    @Transactional(readOnly = true)
    public List<UngroupedStudentDTO> listUngroupedStudents(Long courseId) {
        courseService.assertCourseManageable(courseId);
        return memberMapper.selectUngroupedStudents(courseId).stream().map(row -> {
            UngroupedStudentDTO dto = new UngroupedStudentDTO();
            dto.setUserId(row.getUserId());
            dto.setUsername(row.getUsername());
            dto.setNickname(row.getNickname());
            dto.setClassId(row.getClassId());
            dto.setClassName(row.getClassName());
            return dto;
        }).toList();
    }

    // ------------------------------------------------------------------ 内部工具

    /** 操作审计用：读取小组当前状态（供 {@code @OperationLog.beforeState} 求值）。 */
    @Transactional(readOnly = true)
    public Integer status(Long groupId) {
        return requireGroup(groupId).getStatus();
    }

    private EduGroup requireGroup(Long groupId) {
        EduGroup group = groupId == null ? null : groupMapper.selectById(groupId);
        if (group == null) {
            throw new BusinessException(ApiCode.NOT_FOUND, "小组不存在");
        }
        return group;
    }

    /** 课程下是否已有同名启用小组；{@code excludeId} 用于修改时排除自身。 */
    private boolean activeNameExists(Long courseId, String name, Long excludeId) {
        QueryWrapper<EduGroup> wrapper = new QueryWrapper<EduGroup>()
                .eq("course_id", courseId)
                .eq("name", name)
                .eq("status", EduGroup.STATUS_ACTIVE);
        if (excludeId != null) {
            wrapper.ne("id", excludeId);
        }
        Long count = groupMapper.selectCount(wrapper);
        return count != null && count > 0;
    }

    private void assertClassInCourse(Long courseId, Long classId) {
        Long count = classMapper.selectCount(new QueryWrapper<EduClass>()
                .eq("id", classId).eq("course_id", courseId));
        if (count == null || count == 0) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "班级不属于该课程");
        }
    }

    private String requireName(String raw) {
        String name = raw == null ? "" : raw.trim();
        if (name.isEmpty()) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR, "小组名称不能为空");
        }
        if (name.length() > NAME_MAX_LENGTH) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR,
                    "小组名称不超过 " + NAME_MAX_LENGTH + " 个字符");
        }
        return name;
    }

    private String trimToNull(String raw, int maxLength, String label) {
        if (raw == null) {
            return null;
        }
        String value = raw.trim();
        if (value.isEmpty()) {
            return null;
        }
        if (value.length() > maxLength) {
            throw new BusinessException(ApiCode.VALIDATION_ERROR,
                    label + "不超过 " + maxLength + " 个字符");
        }
        return value;
    }

    private long nullSafe(Long value) {
        return value == null ? 0L : value;
    }

    private GroupDTO toDto(GroupRow row) {
        GroupDTO dto = new GroupDTO();
        dto.setId(row.getId());
        dto.setCourseId(row.getCourseId());
        dto.setClassId(row.getClassId());
        dto.setClassName(row.getClassName());
        dto.setName(row.getName());
        dto.setDescription(row.getDescription());
        dto.setLeaderUserId(row.getLeaderUserId());
        dto.setLeaderName(row.getLeaderName());
        dto.setMemberCount(row.getMemberCount() == null ? 0L : row.getMemberCount());
        dto.setStatus(row.getStatus());
        dto.setCreatedAt(row.getCreatedAt());
        return dto;
    }

    /** 新建/更新后的单条响应：成员数与组长姓名统一按列表口径回填，避免返回 0/空。 */
    private GroupDTO toDto(EduGroup group) {
        GroupRow row = groupMapper.selectGroupSummary(group.getId());
        if (row != null) {
            return toDto(row);
        }
        GroupDTO dto = new GroupDTO();
        dto.setId(group.getId());
        dto.setCourseId(group.getCourseId());
        dto.setClassId(group.getClassId());
        if (group.getClassId() != null) {
            EduClass eduClass = classMapper.selectById(group.getClassId());
            dto.setClassName(eduClass == null ? null : eduClass.getName());
        }
        dto.setName(group.getName());
        dto.setDescription(group.getDescription());
        dto.setLeaderUserId(group.getLeaderUserId());
        dto.setMemberCount(0L);
        dto.setStatus(group.getStatus());
        dto.setCreatedAt(group.getCreatedAt());
        return dto;
    }

    private GroupMemberDTO toDto(MemberRow row) {
        GroupMemberDTO dto = new GroupMemberDTO();
        dto.setUserId(row.getUserId());
        dto.setUsername(row.getUsername());
        dto.setNickname(row.getNickname());
        dto.setMemberRole(row.getMemberRole());
        dto.setClassId(row.getClassId());
        dto.setClassName(row.getClassName());
        dto.setJoinedAt(row.getJoinedAt());
        return dto;
    }
}
