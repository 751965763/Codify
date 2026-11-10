package io.github.kevin.shellforge.web.dto;

import lombok.Getter;
import lombok.Setter;

/**
 * AI 评分请求（V7 新增）。
 */
@Getter
@Setter
public class AiGradeRequest {

    /** 练习记录 ID */
    private Long examRecordId;
}
