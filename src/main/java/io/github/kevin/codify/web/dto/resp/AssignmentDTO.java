package io.github.kevin.codify.web.dto.resp;

/**
 * 作业列表项（G2 扩展）。
 *
 * @param assignment      作业主体字段
 * @param attemptCount    当前用户提交次数
 * @param groupAssignment 是否按小组发布（学生端「小组作业」标识）
 * @param groupName       学生命中的小组名（未命中小组范围时为空）
 * @param scopeLabel      发布范围摘要（全部课程 / 2 个班级、1 个小组…）
 */
public record AssignmentDTO(EduAssignmentDTO assignment, Long attemptCount,
                            Boolean groupAssignment, String groupName, String scopeLabel) {
}
