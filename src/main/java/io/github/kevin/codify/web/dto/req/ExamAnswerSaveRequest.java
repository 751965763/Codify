package io.github.kevin.codify.web.dto.req;

import java.util.List;
import lombok.Getter;
import lombok.Setter;

/**
 * 保存逐题作答请求：PUT /api/exam-sessions/{id}/answers/{answerId}。
 *
 * <p>客观题：selectedKeys 非空；上机题：recordId / hostIds
 * （recordId 由前端开终端前 POST /api/exam-records/start 生成）。
 */
@Getter
@Setter
public class ExamAnswerSaveRequest {

    /** 客观题：选中的选项 key 集合（单选/判断 1 个，多选多个） */
    private List<String> selectedKeys;

    /** 上机题：作答凭证 exam_record.id */
    private Long recordId;

    /** 上机题：本题连接过的主机 ID 集合（留痕，追加合并） */
    private List<Long> hostIds;
}
