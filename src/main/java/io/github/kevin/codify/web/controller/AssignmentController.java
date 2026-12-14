package io.github.kevin.codify.web.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import io.github.kevin.codify.common.R;
import io.github.kevin.codify.common.annotation.OperationLog;
import io.github.kevin.codify.common.enums.OperTypeEnum;
import io.github.kevin.codify.web.dto.resp.AssignmentDTO;
import io.github.kevin.codify.web.dto.req.AssignmentRequest;
import io.github.kevin.codify.web.dto.req.AssignmentTargetRequest;
import io.github.kevin.codify.web.dto.resp.AssignmentTargetDTO;
import io.github.kevin.codify.web.dto.resp.EduAssignmentDTO;
import io.github.kevin.codify.workspace.AssignmentService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 作业 REST 控制器（SRS：GET /api/v1/courses/{id}/assignments 扩展为 /api/v1/assignments）。
 */
@RestController
@RequestMapping("/api/v1/assignments")
@RequiredArgsConstructor
public class AssignmentController {

    private final AssignmentService assignmentService;

    /** 课程下作业列表：教师管理视图或学生课程视图；附带当前用户提交次数。 */
    @SaCheckPermission(value = {"edu:assignment:list", "edu:assignment:view"}, mode = SaMode.OR)
    @GetMapping
    public R<List<AssignmentDTO>> list(@RequestParam Long courseId) {
        return R.ok(assignmentService.listByCourse(courseId));
    }

    @SaCheckPermission("edu:assignment:add")
    @OperationLog(type = OperTypeEnum.ADD, value = "新增作业", menuName = "作业管理")
    @PostMapping
    public R<EduAssignmentDTO> create(@Valid @RequestBody AssignmentRequest request) {
        return R.ok(assignmentService.create(request));
    }

    @SaCheckPermission("edu:assignment:edit")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "修改作业", menuName = "作业管理",
            beforeState = "@assignmentService.status(#p0)", afterState = "#result.data.status")
    @PutMapping("/{id}")
    public R<EduAssignmentDTO> update(@PathVariable Long id, @Valid @RequestBody AssignmentRequest request) {
        return R.ok(assignmentService.update(id, request));
    }

    @SaCheckPermission("edu:assignment:remove")
    @OperationLog(type = OperTypeEnum.DELETE, value = "删除作业", menuName = "作业管理")
    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable Long id) {
        assignmentService.delete(id);
        return R.ok();
    }

    /** 作业发布范围（G2）：空列表表示全课程可见。 */
    @SaCheckPermission("edu:assignment:list")
    @GetMapping("/{id}/targets")
    public R<List<AssignmentTargetDTO>> targets(@PathVariable Long id) {
        return R.ok(assignmentService.listTargets(id));
    }

    /** 覆盖式写入作业发布范围（G2）：班级 / 小组 / 学生三类，全空即全课程。 */
    @SaCheckPermission("edu:assignment:edit")
    @OperationLog(type = OperTypeEnum.UPDATE, value = "设置作业发布范围", menuName = "作业管理")
    @PutMapping("/{id}/targets")
    public R<List<AssignmentTargetDTO>> saveTargets(
            @PathVariable Long id, @Valid @RequestBody AssignmentTargetRequest request) {
        return R.ok(assignmentService.replaceTargets(id, request));
    }
}
