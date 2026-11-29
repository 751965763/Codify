package io.github.kevin.codify.web.dto.resp;

import io.github.kevin.codify.web.dto.resp.DeductionDTO;

import java.util.List;
import lombok.Getter;
import lombok.Setter;

/**
 * AI 评分结果 DTO（V7 新增）。
 *
 * <p>由 AiGradeService 解析大模型返回的 JSON 后构建，前端弹窗直接渲染。
 */
@Getter
@Setter
public class AiGradeResultDTO {

    /** AI 评分得分（0~100） */
    private int score;

    /** 满分 */
    private int maxScore = 100;

    /** AI 评语 */
    private String comment;

    /** 扣分项列表 */
    private List<DeductionDTO> deductions;
}
