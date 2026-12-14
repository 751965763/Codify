package io.github.kevin.codify.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.github.kevin.codify.common.R;
import io.github.kevin.codify.common.annotation.OperationLog;
import io.github.kevin.codify.common.enums.OperTypeEnum;
import io.github.kevin.codify.service.StudentGroupService;
import io.github.kevin.codify.web.dto.req.GroupCreateRequest;
import io.github.kevin.codify.web.dto.req.GroupLeaderRequest;
import io.github.kevin.codify.web.dto.req.GroupMemberAddRequest;
import io.github.kevin.codify.web.dto.req.GroupUpdateRequest;
import io.github.kevin.codify.web.dto.resp.GroupDTO;
import io.github.kevin.codify.web.dto.resp.GroupMemberAddResult;
import io.github.kevin.codify.web.dto.resp.GroupMemberDTO;
import io.github.kevin.codify.web.dto.resp.UngroupedStudentDTO;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 学生分组 REST 控制器（V1.2 G1）。
 *
 * <p>权限码：edu:group:*（读）、edu:group:add/edit/remove（组维护）、
 * edu:group:member:add/remove（成员维护）。学生不授予分组管理权限。
 */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class StudentGroupController {

    private final StudentGroupService studentGroupService;

    /** 课程下小组列表。 */
    @SaCheckPermission("edu:group:list")
    @GetMapping("/courses/{courseId}/groups")
    public R<List<GroupDTO>> list(@PathVariable Long courseId) {
        return R.ok(studentGroupService.listGroups(courseId));
    }

    /** 课程内尚未分组的选课学生。 */
    @SaCheckPermission("edu:group:list")
    @GetMapping("/courses/{courseId}/groups/ungrouped-students")
    public R<List<UngroupedStudentDTO>> ungroupedStudents(@PathVariable Long courseId) {
        return R.ok(studentGroupService.listUngroupedStudents(courseId));
    }

    /** 新增小组。 */
    @SaCheckPermission("edu:group:add")
    @OperationLog(type = OperTypeEnum.ADD, value = "新增学生小组", menuName = "学生分组")
    @PostMapping("/courses/{courseId}/groups")
    public R<GroupDTO> create(@PathVariable Long courseId,
                             @Valid @RequestBody GroupCreateRequest request) {
        return R.ok(studentGroupService.createGroup(courseId, request));
    }

    /** 修改小组（status=0 即归档）。 */
    @SaCheckPermission("edu:group:edit")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "修改学生小组", menuName = "学生分组",
            beforeState = "@studentGroupServiceImpl.status(#p0)", afterState = "#result.data.status")
    @PutMapping("/groups/{groupId}")
    public R<GroupDTO> update(@PathVariable Long groupId,
                             @Valid @RequestBody GroupUpdateRequest request) {
        return R.ok(studentGroupService.updateGroup(groupId, request));
    }

    /** 删除小组（已有作业发布或评分记录时后端拒绝，改归档）。 */
    @SaCheckPermission("edu:group:remove")
    @OperationLog(type = OperTypeEnum.DELETE, value = "删除学生小组", menuName = "学生分组")
    @DeleteMapping("/groups/{groupId}")
    public R<Void> delete(@PathVariable Long groupId) {
        studentGroupService.deleteGroup(groupId);
        return R.ok();
    }

    /** 小组成员明细。 */
    @SaCheckPermission("edu:group:list")
    @GetMapping("/groups/{groupId}/members")
    public R<List<GroupMemberDTO>> members(@PathVariable Long groupId) {
        return R.ok(studentGroupService.listMembers(groupId));
    }

    /** 批量添加成员。 */
    @SaCheckPermission("edu:group:member:add")
    @OperationLog(type = OperTypeEnum.ADD, value = "添加小组成员", menuName = "学生分组")
    @PostMapping("/groups/{groupId}/members")
    public R<GroupMemberAddResult> addMembers(@PathVariable Long groupId,
                                             @Valid @RequestBody GroupMemberAddRequest request) {
        return R.ok(studentGroupService.addMembers(groupId, request));
    }

    /** 移除成员。 */
    @SaCheckPermission("edu:group:member:remove")
    @OperationLog(type = OperTypeEnum.DELETE, value = "移除小组成员", menuName = "学生分组")
    @DeleteMapping("/groups/{groupId}/members/{userId}")
    public R<Void> removeMember(@PathVariable Long groupId, @PathVariable Long userId) {
        studentGroupService.removeMember(groupId, userId);
        return R.ok();
    }

    /** 设置组长。 */
    @SaCheckPermission("edu:group:edit")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "设置小组组长", menuName = "学生分组")
    @PutMapping("/groups/{groupId}/leader")
    public R<Void> setLeader(@PathVariable Long groupId,
                            @Valid @RequestBody GroupLeaderRequest request) {
        studentGroupService.setLeader(groupId, request.getUserId());
        return R.ok();
    }
}
