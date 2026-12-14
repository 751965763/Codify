package io.github.kevin.codify.service;

import io.github.kevin.codify.web.dto.req.GroupCreateRequest;
import io.github.kevin.codify.web.dto.req.GroupMemberAddRequest;
import io.github.kevin.codify.web.dto.req.GroupUpdateRequest;
import io.github.kevin.codify.web.dto.resp.GroupDTO;
import io.github.kevin.codify.web.dto.resp.GroupMemberAddResult;
import io.github.kevin.codify.web.dto.resp.GroupMemberDTO;
import io.github.kevin.codify.web.dto.resp.UngroupedStudentDTO;
import java.util.List;

/**
 * 学生分组服务（V1.2 G1）。
 *
 * <p>课程内建组、成员管理、组长设置与归档。同一课程内一名学生只能属于一个小组；
 * 小组只作为作业发布与评分维度，不共享工作区（详见开发计划 V1.2 决策 D1/D2）。
 */
public interface StudentGroupService {

    /** 课程下小组列表（含成员数与组长）。 */
    List<GroupDTO> listGroups(Long courseId);

    /** 新增小组。 */
    GroupDTO createGroup(Long courseId, GroupCreateRequest request);

    /** 修改小组（字段为空表示不修改；status=0 即归档）。 */
    GroupDTO updateGroup(Long groupId, GroupUpdateRequest request);

    /** 删除小组：已有作业发布或评分记录时拒绝，改为归档。 */
    void deleteGroup(Long groupId);

    /** 小组成员明细。 */
    List<GroupMemberDTO> listMembers(Long groupId);

    /** 批量添加成员：已在其他小组或未选课的学生按原因跳过。 */
    GroupMemberAddResult addMembers(Long groupId, GroupMemberAddRequest request);

    /** 移除成员；若移除的是组长则同时清空组长。 */
    void removeMember(Long groupId, Long userId);

    /** 设置组长（必须是本组成员）。 */
    void setLeader(Long groupId, Long userId);

    /** 课程内尚未分组的选课学生。 */
    List<UngroupedStudentDTO> listUngroupedStudents(Long courseId);
}
