package io.github.kevin.codify.web.dto.resp;

/** 作业发布范围条目（G2）：目标类型 + 目标 ID + 显示名。 */
public record AssignmentTargetDTO(String targetType, Long targetId, String targetName) {
}
