package io.github.kevin.codify.web.dto.resp;

import java.time.LocalDateTime;

/** 小组评分成员行（G3）：分数来源 INDIVIDUAL 表示个人覆盖分，GROUP 表示小组分。 */
public record GroupGradeMemberDTO(Long userId,
                                  String username,
                                  String nickname,
                                  Long submissionId,
                                  Integer attemptNo,
                                  Integer score,
                                  String scoreSource,
                                  LocalDateTime submittedAt) {
}
