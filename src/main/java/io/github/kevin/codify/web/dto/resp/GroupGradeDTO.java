package io.github.kevin.codify.web.dto.resp;

import java.time.LocalDateTime;
import java.util.List;

/** 小组评分视图（G3）：一个小组一行，memberCount 为组内人数，submittedCount 为已提交人数。 */
public record GroupGradeDTO(Long groupId,
                            String groupName,
                            Integer memberCount,
                            Integer submittedCount,
                            Integer score,
                            String comment,
                            LocalDateTime gradedAt,
                            List<GroupGradeMemberDTO> members) {
}
