package io.github.kevin.codify.mapper.projection;

import java.time.LocalDateTime;

/** G3 小组评分查询投影：小组行 + 成员行。 */
public final class GroupGradeProjection {

    private GroupGradeProjection() {
    }

    /** 小组维度：成员数、已提交人数与当前小组分。 */
    public record GroupGradeRow(Long groupId,
                                String groupName,
                                Integer memberCount,
                                Integer submittedCount,
                                Integer score,
                                String comment,
                                LocalDateTime gradedAt) {
    }

    /** 成员维度：该生在此作业的最新一次提交与当前分数来源。 */
    public record GroupGradeMemberRow(Long groupId,
                                      Long userId,
                                      String username,
                                      String nickname,
                                      Long submissionId,
                                      Integer attemptNo,
                                      Integer score,
                                      String scoreSource,
                                      LocalDateTime submittedAt) {
    }
}
