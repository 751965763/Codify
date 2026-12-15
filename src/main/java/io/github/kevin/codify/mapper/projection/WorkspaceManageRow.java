package io.github.kevin.codify.mapper.projection;

import java.time.LocalDateTime;

/**
 * 管理端“课程工作区”列表行：工作区 + 归属学生 + 教学数据计数。
 *
 * @param submissionCount 作业提交数（删除工作区运行记录不删除提交/成绩，仅用于前端风险提示）
 * @param snapshotCount   代码快照数
 */
public record WorkspaceManageRow(
        Long id,
        Long userId,
        String studentName,
        String username,
        String namespace,
        Long sizeBytes,
        LocalDateTime lastActiveAt,
        LocalDateTime createdAt,
        Long submissionCount,
        Long snapshotCount) {
}
