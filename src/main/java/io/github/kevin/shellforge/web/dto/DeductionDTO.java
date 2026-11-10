package io.github.kevin.shellforge.web.dto;

import lombok.Getter;
import lombok.Setter;

/**
 * AI 评分扣分项（V7 新增）。
 */
@Getter
@Setter
public class DeductionDTO {

    /** 扣分原因 */
    private String reason;

    /** 扣分值（负整数，如 -10） */
    private int points;
}
