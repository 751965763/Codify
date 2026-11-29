package io.github.kevin.codify.service.internal;

import io.github.kevin.codify.web.dto.resp.GradeResultDTO;
import java.util.List;

/** 自动评分内部复用能力，供练习重跑与考试交卷使用。 */
public interface ExamGradeServiceInternal {

    /** 纯命令序列评分，不校验记录状态、不写库。 */
    GradeResultDTO gradeInternal(Long examRecordId, Long questionId, List<String> actualCommands);

    /** 加载练习记录对应的历史实际命令。 */
    List<String> loadActualCommandsForRecord(Long practiceSessionId, Long userId, Long hostId);
}
